const API_BASE = "http://localhost:8081/api";
const DESCUENTO_MAYORISTA = 0.15;
const ITEMS_POR_PAGINA_CLIENTE = 5;
const ITEMS_POR_PAGINA_PRODUCTO = 8;
const ITEMS_POR_PAGINA_FACTURA = 5;
const ZONA_HORARIA_AR = "America/Argentina/Mendoza";

interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
}

interface DetalleItem {
  id?: number | null;
  listaPrecioArticuloId?: number | null;
  productoDescripcion: string;
  cantidad: number;
  precioUnitario: number;
  subtotal?: number;
}

interface FacturaDTO {
  numeroFactura?: number | null;
  fechaEmision: string;
  clienteDenominacion: string;
  tipoComprobante?: string | null;
  cbteTipo?: number | null;
  condicionIva: string;
  puntoVentaDescripcion: string;
  tipoMonedaCodigoAfip: string;
  estado?: string;
  cae?: string | null;
  fechaVencimientoCae?: string | null;
  observaciones?: string | null;
  importeTotal: number;
  detalles: DetalleItem[];
}

interface ClienteItem {
  id: number;
  denominacion: string;
  cuitCuil?: string;
  condicionIva?: string;
  condicionIvaDenominacion?: string;
}

interface PuntoVentaItem {
  id: number;
  numero?: number;
  descripcion?: string;
}

interface ArticuloItem {
  id: number;
  codigo?: string;
  denominacion: string;
  precioVenta?: number;
  listaPrecio?: string;
}

interface CatalogosResponse {
  clientes: ClienteItem[];
  condicionesIva: { id: number; denominacion: string }[];
  puntosVenta: PuntoVentaItem[];
  monedas: { codigoAfip: string; denominacion: string }[];
  articulos?: ArticuloItem[];
  totalArticulos?: number;
}

let catalogosCache: CatalogosResponse = {
  clientes: [],
  condicionesIva: [],
  puntosVenta: [],
  monedas: [],
  articulos: [],
  totalArticulos: 0
};

let facturasCache: FacturaDTO[] = [];
let totalFacturasBackend = 0;
let totalPaginasFacturasBackend = 1;
let paginaFacturaActual = 1;

let paginaClienteActual = 1;
let filaProductoActiva: HTMLElement | null = null;
let paginaProductoActual = 1;
let totalProductosBackend = 0;
let totalPaginasProductosBackend = 1;
let productoSearchTimer: number | null = null;
let alertaTimer: number | null = null;

function fechaHoyISOAR(): string {
  const partes = new Intl.DateTimeFormat("en-CA", {
    timeZone: ZONA_HORARIA_AR,
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).formatToParts(new Date());

  const y = partes.find((p) => p.type === "year")?.value ?? "2026";
  const m = partes.find((p) => p.type === "month")?.value ?? "01";
  const d = partes.find((p) => p.type === "day")?.value ?? "01";
  return `${y}-${m}-${d}`;
}

function formatearFechaAR(fecha?: string | null): string {
  if (!fecha) return "-";
  const raw = String(fecha).trim();
  const matchIso = raw.match(/^(\d{4})-(\d{2})-(\d{2})/);
  if (matchIso) {
    return `${matchIso[3]}/${matchIso[2]}/${matchIso[1]}`;
  }
  const parsed = new Date(raw);
  if (Number.isNaN(parsed.getTime())) return raw;
  return new Intl.DateTimeFormat("es-AR", {
    timeZone: ZONA_HORARIA_AR,
    day: "2-digit",
    month: "2-digit",
    year: "numeric"
  }).format(parsed);
}

function fechaHoraAR(): string {
  return new Date().toLocaleString("es-AR", {
    timeZone: ZONA_HORARIA_AR,
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit"
  });
}

function apiLogger(metodo: string, url: string, estado: number | string, detalle?: unknown): void {
  const box = document.getElementById("apiLoggerBox");
  if (!box) return;
  const marcaTiempo = fechaHoraAR();
  const extra = detalle !== undefined ? " -> " + JSON.stringify(detalle) : "";
  const linea = document.createElement("div");
  linea.textContent = `[${marcaTiempo}] ${metodo} ${url} [${estado}]${extra}`;
  box.prepend(linea);
}

function mostrarAlerta(mensaje: string, tipo: "success" | "danger" | "warning", persistente = false): void {
  const box = document.getElementById("alertaBox");
  if (!box) return;

  if (alertaTimer !== null) {
    window.clearTimeout(alertaTimer);
    alertaTimer = null;
  }

  box.className = `alert alert-${tipo} alert-dismissible fade show`;
  box.style.whiteSpace = "pre-line";
  box.innerHTML = `
    <div>${mensaje}</div>
    <button type="button" class="btn-close" aria-label="Cerrar"></button>
  `;
  box.querySelector(".btn-close")?.addEventListener("click", () => box.classList.add("d-none"));
  box.classList.remove("d-none");

  const mantener = persistente || tipo === "danger" || tipo === "warning";
  if (!mantener) {
    alertaTimer = window.setTimeout(() => box.classList.add("d-none"), 8000);
  }
}

function extraerMensajeDeCuerpo(rawText: string, status: number): string {
  const trimmed = rawText.trim();
  if (!trimmed) return `Error HTTP ${status}`;

  try {
    const data = JSON.parse(trimmed) as Record<string, unknown>;
    const partes: string[] = [];

    for (const key of ["message", "detail", "error", "detalle", "motivo", "motivoRechazo", "observaciones"]) {
      const val = data[key];
      if (typeof val === "string" && val.trim() && !partes.includes(val.trim())) {
        if (key === "error" && val.trim() === "Internal Server Error" && partes.length > 0) {
          continue;
        }
        partes.push(val.trim());
      }
    }

    if (Array.isArray(data.errors) && data.errors.length > 0) {
      partes.push(data.errors.map((e) => (typeof e === "string" ? e : JSON.stringify(e))).join(" | "));
    }

    if (partes.length > 0) {
      return partes.join(" — ");
    }
  } catch {
    // Respuesta en texto plano
  }

  return trimmed.length > 400 ? trimmed.slice(0, 400) + "..." : trimmed;
}

async function leerRespuesta<T>(
  metodo: string,
  url: string,
  resp: Response,
  contexto: string
): Promise<{ ok: boolean; status: number; data: T | null; errorMsg: string }> {
  const rawText = await resp.text();
  let parsed: unknown = null;
  if (rawText.trim()) {
    try {
      parsed = JSON.parse(rawText);
    } catch {
      parsed = rawText;
    }
  }

  if (!resp.ok) {
    const errorMsg = extraerMensajeDeCuerpo(rawText, resp.status);
    apiLogger(metodo, url, resp.status, { contexto, error: errorMsg });
    return { ok: false, status: resp.status, data: null, errorMsg };
  }

  apiLogger(metodo, url, resp.status, parsed ?? contexto);
  return { ok: true, status: resp.status, data: (parsed as T) ?? null, errorMsg: "" };
}

function obtenerCondicionIvaCliente(c?: ClienteItem | null): string {
  if (!c) return "Consumidor Final";
  const valor = (c.condicionIva || c.condicionIvaDenominacion || "").trim();
  return valor || "Consumidor Final";
}

function buscarClientePorDenominacion(denominacion: string): ClienteItem | undefined {
  const target = denominacion.trim().toLowerCase();
  return catalogosCache.clientes.find((c) => c.denominacion.trim().toLowerCase() === target);
}

function aplicarClienteSeleccionado(cliente: ClienteItem, fallbackCondicionIva?: string): void {
  const inputCliente = document.getElementById("clienteSeleccionadoInput") as HTMLInputElement | null;
  const inputCondicion = document.getElementById("condicionIvaInput") as HTMLInputElement | null;

  if (inputCliente) inputCliente.value = cliente.denominacion;
  if (inputCondicion) {
    const condicion =
      cliente.condicionIva || cliente.condicionIvaDenominacion || fallbackCondicionIva || "Consumidor Final";
    inputCondicion.value = condicion;
  }
}

function obtenerListaPrecioActiva(): string {
  return ((document.getElementById("listaPrecioSelect") as HTMLSelectElement | null)?.value || "Minorista").trim();
}

function obtenerPrecioPorLista(precioBase: number): number {
  const lista = obtenerListaPrecioActiva();
  const final = lista.toLowerCase() === "mayorista" ? precioBase * (1 - DESCUENTO_MAYORISTA) : precioBase;
  return Math.round(final * 100) / 100;
}

function formatearPuntoVenta(pv: PuntoVentaItem, indice: number): string {
  if (pv.descripcion && pv.descripcion.trim() !== "" && pv.descripcion !== "undefined") {
    return pv.descripcion.trim();
  }
  const nro = pv.numero ?? indice + 1;
  return `Sucursal ${nro === 2 ? "Central" : nro === 3 ? "Norte" : `Pto. Vta. ${nro}`}`;
}

function obtenerTipoFactura(f: FacturaDTO): string {
  if (f.tipoComprobante && f.tipoComprobante.trim() !== "") {
    const raw = f.tipoComprobante.trim().toUpperCase();
    if (raw === "A" || raw.includes("FACTURA A")) return "Factura A";
    if (raw === "B" || raw.includes("FACTURA B")) return "Factura B";
    if (raw === "C" || raw.includes("FACTURA C")) return "Factura C";
    return f.tipoComprobante;
  }

  if (f.cbteTipo === 1 || f.cbteTipo === 2 || f.cbteTipo === 3) return "Factura A";
  if (f.cbteTipo === 6 || f.cbteTipo === 7 || f.cbteTipo === 8) return "Factura B";
  if (f.cbteTipo === 11 || f.cbteTipo === 12 || f.cbteTipo === 13) return "Factura C";

  const iva = (f.condicionIva || "").toLowerCase();
  if (iva.includes("responsable inscripto")) return "Factura A";
  if (iva.includes("consumidor final") || iva.includes("exento")) return "Factura B";
  return "Factura C";
}

async function consultarProductosPagina(
  page: number,
  size: number,
  listaPrecio: string,
  q = ""
): Promise<PageResponse<ArticuloItem>> {
  const params = new URLSearchParams({
    page: String(Math.max(0, page)),
    size: String(size),
    listaPrecio
  });
  if (q.trim()) params.append("q", q.trim());

  const url = `${API_BASE}/productos?${params.toString()}`;
  const resp = await fetch(url);
  const res = await leerRespuesta<PageResponse<ArticuloItem> | ArticuloItem[]>(
    "GET",
    url,
    resp,
    "Listar productos paginados"
  );

  if (!res.ok || !res.data) {
    throw new Error(res.errorMsg || `Error HTTP ${res.status}`);
  }

  if (Array.isArray(res.data)) {
    return {
      content: res.data,
      totalElements: res.data.length,
      totalPages: 1,
      number: 0
    };
  }

  return {
    content: Array.isArray(res.data.content) ? res.data.content : [],
    totalElements: res.data.totalElements ?? 0,
    totalPages: Math.max(1, res.data.totalPages ?? 1),
    number: res.data.number ?? 0
  };
}

async function cargarCatalogos(): Promise<void> {
  const url = `${API_BASE}/catalogos`;
  try {
    const resp = await fetch(url);
    const res = await leerRespuesta<CatalogosResponse>("GET", url, resp, "Cargar catálogos");
    if (!res.ok || !res.data) {
      mostrarAlerta(`Error al cargar catálogos (${res.status}): ${res.errorMsg}`, "danger");
      return;
    }
    catalogosCache = res.data;

    const badgeProd = document.getElementById("cantidadProductosBadge");
    if (badgeProd) {
      const total =
        catalogosCache.totalArticulos ??
        totalProductosBackend ??
        catalogosCache.articulos?.length ??
        0;
      badgeProd.textContent = String(total);
    }

    const filtroIva = document.getElementById("filtroCondicionIva") as HTMLSelectElement | null;
    const selNuevoClienteIva = document.getElementById("nuevoClienteCondicionIva") as HTMLSelectElement | null;
    const selPv = document.getElementById("puntoVentaSelect") as HTMLSelectElement | null;
    const selMon = document.getElementById("monedaSelect") as HTMLSelectElement | null;

    if (filtroIva) {
      filtroIva.innerHTML = `<option value="">Todas</option>`;
      catalogosCache.condicionesIva.forEach((c) => {
        filtroIva.innerHTML += `<option value="${c.denominacion}">${c.denominacion}</option>`;
      });
    }
    if (selNuevoClienteIva) {
      const opcionesBase = catalogosCache.condicionesIva.map((c) => c.denominacion);
      const tieneConsumidorFinal = opcionesBase.some((d) => d.toLowerCase().includes("consumidor final"));
      const opcionesFinales = tieneConsumidorFinal ? opcionesBase : ["Consumidor Final", ...opcionesBase];

      selNuevoClienteIva.innerHTML = opcionesFinales
        .map((denominacion) => `<option value="${denominacion}">${denominacion}</option>`)
        .join("");
    }
    if (selPv) {
      selPv.innerHTML = catalogosCache.puntosVenta
        .map((p, idx) => {
          const nombrePv = formatearPuntoVenta(p, idx);
          return `<option value="${nombrePv}">${nombrePv}</option>`;
        })
        .join("");
    }
    if (selMon) {
      selMon.innerHTML = `<option value="ARS">ARS - Peso Argentino</option>`;
    }

    renderizarPaginaClientes();
  } catch (err) {
    const msg = err instanceof Error ? err.message : String(err);
    apiLogger("GET", url, "ERROR", msg);
    mostrarAlerta(`Excepción al cargar catálogos desde :8081: ${msg}`, "danger");
  }
}

function renderizarPaginaClientes(): void {
  const listaEl = document.getElementById("clienteListaPagina");
  const infoEl = document.getElementById("clientePaginaInfo");
  const textoFiltro = ((document.getElementById("clienteBuscarTexto") as HTMLInputElement | null)?.value || "")
    .trim()
    .toLowerCase();

  if (!listaEl || !infoEl) return;

  const filtrados = catalogosCache.clientes.filter(
    (c) =>
      c.denominacion.toLowerCase().includes(textoFiltro) ||
      (c.cuitCuil || "").toLowerCase().includes(textoFiltro) ||
      obtenerCondicionIvaCliente(c).toLowerCase().includes(textoFiltro)
  );

  const totalPaginas = Math.max(1, Math.ceil(filtrados.length / ITEMS_POR_PAGINA_CLIENTE));
  if (paginaClienteActual > totalPaginas) paginaClienteActual = totalPaginas;

  const inicio = (paginaClienteActual - 1) * ITEMS_POR_PAGINA_CLIENTE;
  const paginaItems = filtrados.slice(inicio, inicio + ITEMS_POR_PAGINA_CLIENTE);

  if (paginaItems.length === 0) {
    listaEl.innerHTML = `<div class="p-2 text-muted small text-center">No se encontraron clientes. Usá "+ Agregar Cliente".</div>`;
  } else {
    listaEl.innerHTML = paginaItems
      .map((c) => {
        const ivaCliente = obtenerCondicionIvaCliente(c);
        return `
          <div class="picker-item border-bottom" data-cliente-nombre="${c.denominacion}">
            <div>
              <strong>${c.denominacion}</strong>
              <div class="small text-muted">CUIT: ${c.cuitCuil || "-"} · ${ivaCliente}</div>
            </div>
            <span class="badge bg-light text-dark border">Elegir</span>
          </div>
        `;
      })
      .join("");
  }

  infoEl.textContent = `Pág. ${paginaClienteActual}/${totalPaginas} (${filtrados.length})`;

  listaEl.querySelectorAll("[data-cliente-nombre]").forEach((el) => {
    el.addEventListener("click", () => {
      const nombre = el.getAttribute("data-cliente-nombre") || "";
      const cliente = buscarClientePorDenominacion(nombre);
      if (cliente) {
        aplicarClienteSeleccionado(cliente);
      } else {
        const inputCliente = document.getElementById("clienteSeleccionadoInput") as HTMLInputElement | null;
        if (inputCliente) inputCliente.value = nombre;
      }
      document.getElementById("clientePickerPopover")?.classList.add("d-none");
    });
  });
}

function abrirVentanaProductos(fila: HTMLElement): void {
  filaProductoActiva = fila;
  paginaProductoActual = 1;

  let popover = document.getElementById("productoPickerPopover");
  if (!popover) {
    popover = document.createElement("div");
    popover.id = "productoPickerPopover";
    popover.className = "picker-popover";
    popover.innerHTML = `
      <div class="d-flex gap-2 mb-2">
        <input type="text" id="productoBuscarTexto" class="form-control form-control-sm" placeholder="Filtrar producto por nombre o código..." />
        <button type="button" id="btnAbrirNuevoProductoDesdePicker" class="btn btn-sm btn-success text-nowrap">+ Agregar Producto</button>
        <button type="button" id="btnCerrarProductoPicker" class="btn btn-sm btn-outline-secondary">X</button>
      </div>
      <div id="productoListaPagina" class="picker-list border rounded mb-2"></div>
      <div class="d-flex justify-content-between align-items-center">
        <button type="button" id="btnProductoPrev" class="btn btn-sm btn-outline-secondary">Anterior</button>
        <span id="productoPaginaInfo" class="small text-muted">Pág. 1/1</span>
        <button type="button" id="btnProductoNext" class="btn btn-sm btn-outline-secondary">Siguiente</button>
      </div>
    `;
    document.body.appendChild(popover);

    document.getElementById("productoBuscarTexto")?.addEventListener("input", () => {
      if (productoSearchTimer !== null) {
        window.clearTimeout(productoSearchTimer);
      }
      productoSearchTimer = window.setTimeout(() => {
        paginaProductoActual = 1;
        void renderizarPaginaProductos();
      }, 250);
    });
    document.getElementById("btnProductoPrev")?.addEventListener("click", () => {
      if (paginaProductoActual > 1) {
        paginaProductoActual--;
        void renderizarPaginaProductos();
      }
    });
    document.getElementById("btnProductoNext")?.addEventListener("click", () => {
      if (paginaProductoActual < totalPaginasProductosBackend) {
        paginaProductoActual++;
        void renderizarPaginaProductos();
      }
    });
    document.getElementById("btnCerrarProductoPicker")?.addEventListener("click", () => {
      popover?.classList.add("d-none");
    });
    document.getElementById("btnAbrirNuevoProductoDesdePicker")?.addEventListener("click", () => {
      popover?.classList.add("d-none");
      document.getElementById("modalNuevoProducto")?.classList.remove("d-none");
    });
  }

  const rect = fila.getBoundingClientRect();
  popover.style.position = "fixed";
  popover.style.top = `${Math.min(rect.bottom + 4, window.innerHeight - 310)}px`;
  popover.style.left = `${rect.left}px`;
  popover.style.width = `${Math.min(rect.width, 620)}px`;
  popover.style.right = "auto";
  popover.classList.remove("d-none");

  const inputFiltro = document.getElementById("productoBuscarTexto") as HTMLInputElement | null;
  if (inputFiltro) {
    inputFiltro.value = "";
    inputFiltro.focus();
  }
  void renderizarPaginaProductos();
}

async function renderizarPaginaProductos(): Promise<void> {
  const listaEl = document.getElementById("productoListaPagina");
  const infoEl = document.getElementById("productoPaginaInfo");
  const btnPrev = document.getElementById("btnProductoPrev") as HTMLButtonElement | null;
  const btnNext = document.getElementById("btnProductoNext") as HTMLButtonElement | null;
  const listaSeleccionada = obtenerListaPrecioActiva();
  const textoFiltro = ((document.getElementById("productoBuscarTexto") as HTMLInputElement | null)?.value || "").trim();

  if (!listaEl || !infoEl) return;

  listaEl.innerHTML = `<div class="p-2 text-muted small text-center">Cargando productos...</div>`;
  if (btnPrev) btnPrev.disabled = true;
  if (btnNext) btnNext.disabled = true;

  try {
    const pageData = await consultarProductosPagina(
      paginaProductoActual - 1,
      ITEMS_POR_PAGINA_PRODUCTO,
      listaSeleccionada,
      textoFiltro
    );

    totalProductosBackend = pageData.totalElements;
    totalPaginasProductosBackend = Math.max(1, pageData.totalPages);
    if (paginaProductoActual > totalPaginasProductosBackend) {
      paginaProductoActual = totalPaginasProductosBackend;
    }

    const badgeProd = document.getElementById("cantidadProductosBadge");
    if (badgeProd && !textoFiltro) {
      badgeProd.textContent = String(totalProductosBackend);
    }

    if (pageData.content.length === 0) {
      listaEl.innerHTML = `<div class="p-2 text-muted small text-center">No se encontraron productos para la lista ${listaSeleccionada}. Usá "+ Agregar Producto".</div>`;
    } else {
      listaEl.innerHTML = pageData.content
        .map((a) => {
          const precioCalc = Math.round((a.precioVenta ?? 0) * 100) / 100;
          return `
            <div class="picker-item border-bottom" data-prod-nombre="${a.denominacion}" data-prod-precio="${precioCalc}">
              <div>
                <strong>${a.denominacion}</strong>
                <span class="small text-muted ms-1">(${a.codigo || ""})</span>
              </div>
              <span class="badge bg-primary">ARS ${precioCalc.toFixed(2)}</span>
            </div>
          `;
        })
        .join("");
    }

    infoEl.textContent = `Pág. ${paginaProductoActual}/${totalPaginasProductosBackend} (${totalProductosBackend})`;
    if (btnPrev) btnPrev.disabled = paginaProductoActual <= 1;
    if (btnNext) btnNext.disabled = paginaProductoActual >= totalPaginasProductosBackend;

    listaEl.querySelectorAll("[data-prod-nombre]").forEach((el) => {
      el.addEventListener("click", () => {
        if (!filaProductoActiva) return;
        const nombre = el.getAttribute("data-prod-nombre") || "";
        const precio = Number(el.getAttribute("data-prod-precio") || 0);
        const descInput = filaProductoActiva.querySelector(".item-desc") as HTMLInputElement | null;
        const precioInput = filaProductoActiva.querySelector(".item-precio") as HTMLInputElement | null;
        if (descInput) descInput.value = nombre;
        if (precioInput) precioInput.value = String(precio);
        recalcularTotal();
        document.getElementById("productoPickerPopover")?.classList.add("d-none");
      });
    });
  } catch (err) {
    const msg = err instanceof Error ? err.message : String(err);
    listaEl.innerHTML = `<div class="p-2 text-danger small text-center">Error al cargar productos: ${msg}</div>`;
    infoEl.textContent = "Pág. 1/1 (0)";
    mostrarAlerta(`Error al consultar /api/productos: ${msg}`, "danger");
  }
}

async function listarFacturas(resetPagina = true): Promise<void> {
  if (resetPagina) paginaFacturaActual = 1;

  const num = (document.getElementById("filtroNumero") as HTMLInputElement | null)?.value.trim() || "";
  const cli = (document.getElementById("filtroCliente") as HTMLInputElement | null)?.value.trim() || "";
  const iva = (document.getElementById("filtroCondicionIva") as HTMLSelectElement | null)?.value || "";

  const params = new URLSearchParams({
    page: String(Math.max(0, paginaFacturaActual - 1)),
    size: String(ITEMS_POR_PAGINA_FACTURA)
  });
  if (num) params.append("numeroFactura", num);
  if (cli) params.append("clienteDenominacion", cli);
  if (iva) params.append("condicionIva", iva);

  const url = `${API_BASE}/facturas?${params.toString()}`;

  try {
    const resp = await fetch(url);
    const res = await leerRespuesta<PageResponse<FacturaDTO> | FacturaDTO[]>(
      "GET",
      url,
      resp,
      "Listar facturas"
    );
    if (!res.ok || !res.data) {
      mostrarAlerta(`No se pudieron listar las facturas (${res.status}): ${res.errorMsg}`, "danger");
      return;
    }

    if (Array.isArray(res.data)) {
      facturasCache = res.data;
      totalFacturasBackend = res.data.length;
      totalPaginasFacturasBackend = 1;
      paginaFacturaActual = 1;
    } else {
      facturasCache = Array.isArray(res.data.content) ? res.data.content : [];
      totalFacturasBackend = res.data.totalElements ?? facturasCache.length;
      totalPaginasFacturasBackend = Math.max(1, res.data.totalPages ?? 1);
      paginaFacturaActual = (res.data.number ?? 0) + 1;
    }

    renderizarTabla(facturasCache);
  } catch (err) {
    const msg = err instanceof Error ? err.message : String(err);
    apiLogger("GET", url, "ERROR", msg);
    mostrarAlerta(`Excepción al conectar con el backend en :8081: ${msg}`, "danger");
  }
}

function renderizarControlesPaginacionFacturas(totalItems: number, totalPaginas: number): void {
  const tbody = document.getElementById("tablaFacturasBody");
  const tabla = tbody?.closest("table");
  const contenedor = tabla?.parentElement;
  if (!contenedor) return;

  let barra = document.getElementById("paginacionFacturasBar");
  if (!barra) {
    barra = document.createElement("div");
    barra.id = "paginacionFacturasBar";
    barra.className = "d-flex justify-content-between align-items-center mt-2";
    barra.innerHTML = `
      <button type="button" id="btnFacturaPrev" class="btn btn-sm btn-outline-secondary">Anterior</button>
      <span id="facturaPaginaInfo" class="small text-muted">Pág. 1/1</span>
      <button type="button" id="btnFacturaNext" class="btn btn-sm btn-outline-secondary">Siguiente</button>
    `;
    contenedor.appendChild(barra);

    document.getElementById("btnFacturaPrev")?.addEventListener("click", () => {
      if (paginaFacturaActual > 1) {
        paginaFacturaActual--;
        void listarFacturas(false);
      }
    });

    document.getElementById("btnFacturaNext")?.addEventListener("click", () => {
      if (paginaFacturaActual < totalPaginasFacturasBackend) {
        paginaFacturaActual++;
        void listarFacturas(false);
      }
    });
  }

  const btnPrev = document.getElementById("btnFacturaPrev") as HTMLButtonElement | null;
  const btnNext = document.getElementById("btnFacturaNext") as HTMLButtonElement | null;
  const infoEl = document.getElementById("facturaPaginaInfo");

  if (btnPrev) btnPrev.disabled = paginaFacturaActual <= 1;
  if (btnNext) btnNext.disabled = paginaFacturaActual >= totalPaginas;
  if (infoEl) infoEl.textContent = `Pág. ${paginaFacturaActual}/${totalPaginas} (${totalItems})`;
}

function renderizarTabla(facturas: FacturaDTO[]): void {
  const tbody = document.getElementById("tablaFacturasBody");
  if (!tbody) return;
  tbody.innerHTML = "";

  if (!Array.isArray(facturas) || facturas.length === 0) {
    tbody.innerHTML = `<tr><td colspan="11" class="text-center text-muted">Sin comprobantes</td></tr>`;
    renderizarControlesPaginacionFacturas(0, 1);
    return;
  }

  facturas.forEach((f) => {
    const fechaTxt = formatearFechaAR(f.fechaEmision);
    const tipoFactura = obtenerTipoFactura(f);
    const estadoActual = f.estado ?? "BORRADOR";
    const estaEmitida = estadoActual === "EMITIDA";
    const estaAnulada = estadoActual === "ANULADA";
    const badgeEstado = estaAnulada ? "bg-danger" : estaEmitida ? "bg-success" : "bg-secondary";
    const pvTexto =
      f.puntoVentaDescripcion && f.puntoVentaDescripcion !== "undefined"
        ? f.puntoVentaDescripcion
        : "Sucursal Central";

    const bloquearEdicionEmision = estaEmitida || estaAnulada;
    const botonPrimerAccion = estaEmitida
      ? `<button class="btn btn-outline-info" data-accion="pdf" data-num="${f.numeroFactura}" title="Ver PDF e imprimir">PDF</button>`
      : `<button class="btn btn-outline-primary" data-accion="editar" data-num="${f.numeroFactura}" ${estaAnulada ? "disabled title='No se puede editar una factura anulada'" : ""}>Editar</button>`;

    const botonTercerAccion = estaEmitida
      ? `<button class="btn btn-outline-warning" data-accion="anular" data-num="${f.numeroFactura}">Anular</button>`
      : estaAnulada
        ? `<button class="btn btn-outline-secondary" data-accion="anular" data-num="${f.numeroFactura}" disabled title="Factura ya anulada">Anular</button>`
        : `<button class="btn btn-outline-danger" data-accion="eliminar" data-num="${f.numeroFactura}">Borrar</button>`;

    const tr = document.createElement("tr");
    tr.innerHTML = `
      <td><strong>#${f.numeroFactura ?? ""}</strong></td>
      <td>${fechaTxt}</td>
      <td>${f.clienteDenominacion ?? ""}</td>
      <td><span class="badge bg-dark">${tipoFactura}</span></td>
      <td>${f.condicionIva ?? ""}</td>
      <td>${pvTexto}</td>
      <td><span class="badge bg-info text-dark">ARS</span></td>
      <td><span class="badge ${badgeEstado}">${estadoActual}</span></td>
      <td>${f.cae ?? "-"}</td>
      <td class="text-end">ARS ${(f.importeTotal ?? 0).toFixed(2)}</td>
      <td class="text-center">
        <div class="btn-group btn-group-sm">
          ${botonPrimerAccion}
          <button class="btn btn-outline-success" data-accion="emitir" data-num="${f.numeroFactura}" ${bloquearEdicionEmision ? "disabled" : ""}>Emitir</button>
          ${botonTercerAccion}
        </div>
      </td>
    `;
    tbody.appendChild(tr);
  });

  renderizarControlesPaginacionFacturas(totalFacturasBackend, totalPaginasFacturasBackend);
}

async function verPdfFactura(numero: number): Promise<void> {
  const url = `${API_BASE}/facturas/${numero}`;
  let factura: FacturaDTO | null = null;

  try {
    const resp = await fetch(url);
    const res = await leerRespuesta<FacturaDTO>("GET", url, resp, `PDF factura #${numero}`);
    if (!res.ok || !res.data) {
      mostrarAlerta(`No se pudo cargar la factura #${numero} para PDF (${res.status}): ${res.errorMsg}`, "danger");
      return;
    }
    factura = res.data;
  } catch (err) {
    const msg = err instanceof Error ? err.message : String(err);
    apiLogger("GET", url, "ERROR", msg);
    mostrarAlerta(`Excepción al obtener factura #${numero} para PDF: ${msg}`, "danger");
    return;
  }

  const ventana = window.open("", "_blank", "width=820,height=900");
  if (!ventana) {
    mostrarAlerta("Permití las ventanas emergentes en el navegador para ver el PDF", "warning");
    return;
  }

  const fechaTxt = formatearFechaAR(factura.fechaEmision);
  const fechaImpresionTxt = fechaHoraAR();
  const tipoComprobante = obtenerTipoFactura(factura);
  const filasHtml = (factura.detalles || [])
    .map((d) => {
      const cant = d.cantidad ?? 0;
      const precio = d.precioUnitario ?? 0;
      const sub = d.subtotal ?? cant * precio;
      return `
        <tr>
          <td>${d.productoDescripcion}</td>
          <td style="text-align:right;">${cant}</td>
          <td style="text-align:right;">ARS ${precio.toFixed(2)}</td>
          <td style="text-align:right;">ARS ${sub.toFixed(2)}</td>
        </tr>
      `;
    })
    .join("");

  ventana.document.write(`
    <!DOCTYPE html>
    <html lang="es">
    <head>
      <meta charset="UTF-8" />
      <title>Factura #${factura.numeroFactura ?? numero}</title>
      <style>
        body { font-family: Arial, sans-serif; margin: 32px; color: #222; }
        .header { display: flex; justify-content: space-between; border-bottom: 2px solid #222; padding-bottom: 12px; margin-bottom: 20px; }
        .meta { display: grid; grid-template-columns: 1fr 1fr; gap: 8px 24px; margin-bottom: 20px; font-size: 14px; }
        table { width: 100%; border-collapse: collapse; margin-top: 12px; }
        th, td { border: 1px solid #ccc; padding: 8px; font-size: 14px; }
        th { background: #f4f4f4; text-align: left; }
        .total { text-align: right; font-size: 18px; font-weight: bold; margin-top: 16px; }
        .footer-fecha { margin-top: 24px; font-size: 12px; color: #666; }
        .no-print { margin-bottom: 16px; }
        @media print { .no-print { display: none; } body { margin: 12px; } }
      </style>
    </head>
    <body>
      <div class="no-print">
        <button onclick="window.print()">Imprimir / Guardar como PDF</button>
      </div>
      <div class="header">
        <div>
          <h2 style="margin:0;">${tipoComprobante}</h2>
          <div>Comprobante N° #${factura.numeroFactura ?? numero}</div>
          <div>Estado: <strong>${factura.estado ?? "EMITIDA"}</strong></div>
        </div>
        <div style="text-align:right;">
          <div><strong>Fecha:</strong> ${fechaTxt}</div>
          <div><strong>CAE:</strong> ${factura.cae ?? "-"}</div>
          <div><strong>Moneda:</strong> ${factura.tipoMonedaCodigoAfip || "ARS"}</div>
        </div>
      </div>
      <div class="meta">
        <div><strong>Cliente:</strong> ${factura.clienteDenominacion || "-"}</div>
        <div><strong>Condición IVA:</strong> ${factura.condicionIva || "-"}</div>
        <div><strong>Punto de Venta:</strong> ${factura.puntoVentaDescripcion || "-"}</div>
      </div>
      <table>
        <thead>
          <tr>
            <th>Producto / Descripción</th>
            <th style="text-align:right;">Cantidad</th>
            <th style="text-align:right;">Precio Unit.</th>
            <th style="text-align:right;">Subtotal</th>
          </tr>
        </thead>
        <tbody>
          ${filasHtml || `<tr><td colspan="4" style="text-align:center;">Sin ítems</td></tr>`}
        </tbody>
      </table>
      <div class="total">Total: ARS ${(factura.importeTotal ?? 0).toFixed(2)}</div>
      <div class="footer-fecha">Emitido / consultado: ${fechaImpresionTxt}</div>
      <script>
        window.onload = function () { setTimeout(function () { window.print(); }, 200); };
      </script>
    </body>
    </html>
  `);
  ventana.document.close();
}

async function agregarFilaItem(item?: DetalleItem): Promise<void> {
  const cont = document.getElementById("contenedorItems");
  if (!cont) return;

  const listaActiva = obtenerListaPrecioActiva();
  let primerArt: ArticuloItem | undefined;

  if (!item) {
    try {
      const page = await consultarProductosPagina(0, 1, listaActiva);
      primerArt = page.content[0];
    } catch {
      primerArt = catalogosCache.articulos?.[0];
    }
  }

  const descVal = item?.productoDescripcion || (primerArt?.denominacion ?? "Producto 001");
  const cantVal = item?.cantidad ?? 1;
  let precioVal = item?.precioUnitario ?? primerArt?.precioVenta ?? 550;

  if (item?.precioUnitario === undefined && item?.productoDescripcion) {
    try {
      const page = await consultarProductosPagina(0, 1, listaActiva, descVal);
      const exacto =
        page.content.find((a) => a.denominacion.toLowerCase() === descVal.toLowerCase()) || page.content[0];
      if (exacto?.precioVenta !== undefined) {
        precioVal = Math.round(exacto.precioVenta * 100) / 100;
      }
    } catch {
      // Mantiene precio por defecto
    }
  } else {
    precioVal = Math.round(precioVal * 100) / 100;
  }

  const fila = document.createElement("div");
  fila.className = "row g-2 align-items-center item-row border p-2 rounded bg-light";
  fila.innerHTML = `
    <div class="col-md-5">
      <div class="input-group">
        <input type="text" class="form-control item-desc" value="${descVal}" readonly />
        <button type="button" class="btn btn-outline-primary btn-buscar-prod">Buscar</button>
      </div>
    </div>
    <div class="col-md-2">
      <input type="number" class="form-control item-cant" min="1" value="${cantVal}" />
    </div>
    <div class="col-md-3">
      <input type="number" class="form-control item-precio bg-body-secondary text-muted opacity-75" step="0.01" min="0" value="${precioVal}" readonly tabindex="-1" title="Precio determinado por la lista de precios" />
    </div>
    <div class="col-md-2 text-end">
      <button type="button" class="btn btn-sm btn-outline-danger btn-quitar-item">Quitar</button>
    </div>
  `;

  fila.querySelector(".btn-buscar-prod")?.addEventListener("click", () => abrirVentanaProductos(fila));
  fila.querySelector(".item-cant")?.addEventListener("input", recalcularTotal);
  fila.querySelector(".btn-quitar-item")?.addEventListener("click", () => {
    fila.remove();
    recalcularTotal();
  });

  cont.appendChild(fila);
  recalcularTotal();
}

async function actualizarPreciosPorLista(): Promise<void> {
  const listaActiva = obtenerListaPrecioActiva();
  const filas = Array.from(document.querySelectorAll(".item-row"));

  await Promise.all(
    filas.map(async (fila) => {
      const desc = (fila.querySelector(".item-desc") as HTMLInputElement).value.trim();
      const precioEl = fila.querySelector(".item-precio") as HTMLInputElement;
      if (!desc) return;

      try {
        const page = await consultarProductosPagina(0, 5, listaActiva, desc);
        const encontrado =
          page.content.find((a) => a.denominacion.toLowerCase() === desc.toLowerCase()) || page.content[0];
        if (encontrado && encontrado.precioVenta !== undefined) {
          precioEl.value = String(Math.round(encontrado.precioVenta * 100) / 100);
        }
      } catch {
        // Mantiene precio actual si falla la consulta
      }
    })
  );

  recalcularTotal();
}

function recalcularTotal(): number {
  let total = 0;
  document.querySelectorAll(".item-row").forEach((fila) => {
    const cant = parseFloat((fila.querySelector(".item-cant") as HTMLInputElement).value) || 0;
    const precio = parseFloat((fila.querySelector(".item-precio") as HTMLInputElement).value) || 0;
    total += cant * precio;
  });
  const badge = document.getElementById("totalCalculado");
  if (badge) badge.textContent = `ARS ${total.toFixed(2)}`;
  return total;
}

function sincronizarVistaFechaEmision(): void {
  const inputFecha = document.getElementById("fechaEmision") as HTMLInputElement | null;
  const labelFecha = document.getElementById("fechaEmisionAr");
  if (inputFecha && labelFecha) {
    labelFecha.textContent = formatearFechaAR(inputFecha.value);
  }
}

function abrirFormularioNueva(): void {
  (document.getElementById("editandoNumero") as HTMLInputElement).value = "";
  (document.getElementById("tituloFormulario") as HTMLElement).textContent = "Nueva Factura";
  (document.getElementById("fechaEmision") as HTMLInputElement).value = fechaHoyISOAR();
  sincronizarVistaFechaEmision();

  const primerCliente = catalogosCache.clientes[0];
  if (primerCliente) {
    aplicarClienteSeleccionado(primerCliente);
  } else {
    (document.getElementById("clienteSeleccionadoInput") as HTMLInputElement).value = "";
    (document.getElementById("condicionIvaInput") as HTMLInputElement).value = "Consumidor Final";
  }

  const cont = document.getElementById("contenedorItems");
  if (cont) cont.innerHTML = "";
  void agregarFilaItem();
  document.getElementById("panelFormulario")?.classList.remove("d-none");
}

async function abrirFormularioEditar(numero: number): Promise<void> {
  const url = `${API_BASE}/facturas/${numero}`;
  try {
    const resp = await fetch(url);
    const res = await leerRespuesta<FacturaDTO>("GET", url, resp, `Abrir factura #${numero}`);
    if (!res.ok || !res.data) {
      mostrarAlerta(`No se pudo cargar la factura #${numero} (${res.status}): ${res.errorMsg}`, "danger");
      return;
    }
    const f = res.data;

    if (f.estado === "EMITIDA" || f.estado === "ANULADA") {
      mostrarAlerta(`No se puede editar una factura en estado ${f.estado}`, "warning");
      return;
    }

    (document.getElementById("editandoNumero") as HTMLInputElement).value = String(numero);
    (document.getElementById("tituloFormulario") as HTMLElement).textContent = `Editar Factura #${numero}`;
    (document.getElementById("fechaEmision") as HTMLInputElement).value = (f.fechaEmision || "").substring(0, 10);
    sincronizarVistaFechaEmision();

    const clienteEncontrado = buscarClientePorDenominacion(f.clienteDenominacion || "");
    if (clienteEncontrado) {
      aplicarClienteSeleccionado(clienteEncontrado, f.condicionIva);
    } else {
      (document.getElementById("clienteSeleccionadoInput") as HTMLInputElement).value = f.clienteDenominacion || "";
      (document.getElementById("condicionIvaInput") as HTMLInputElement).value = f.condicionIva || "Consumidor Final";
    }

    (document.getElementById("puntoVentaSelect") as HTMLSelectElement).value = f.puntoVentaDescripcion || "";
    (document.getElementById("monedaSelect") as HTMLSelectElement).value = "ARS";

    const cont = document.getElementById("contenedorItems");
    if (cont) cont.innerHTML = "";
    for (const d of f.detalles || []) {
      await agregarFilaItem(d);
    }

    document.getElementById("panelFormulario")?.classList.remove("d-none");
  } catch (err) {
    const msg = err instanceof Error ? err.message : String(err);
    apiLogger("GET", url, "ERROR", msg);
    mostrarAlerta(`Excepción al abrir factura #${numero}: ${msg}`, "danger");
  }
}

async function guardarFactura(): Promise<void> {
  const editNum = (document.getElementById("editandoNumero") as HTMLInputElement).value.trim();
  const clienteDenominacion = (document.getElementById("clienteSeleccionadoInput") as HTMLInputElement).value.trim();
  const clienteObj = buscarClientePorDenominacion(clienteDenominacion);
  const condicionIva =
    (clienteObj ? obtenerCondicionIvaCliente(clienteObj) : "") ||
    (document.getElementById("condicionIvaInput") as HTMLInputElement).value.trim() ||
    "Consumidor Final";

  const detalles: DetalleItem[] = [];
  document.querySelectorAll(".item-row").forEach((fila) => {
    const desc = (fila.querySelector(".item-desc") as HTMLInputElement).value.trim();
    const cant = parseInt((fila.querySelector(".item-cant") as HTMLInputElement).value, 10) || 1;
    const precio = parseFloat((fila.querySelector(".item-precio") as HTMLInputElement).value) || 0;
    detalles.push({
      productoDescripcion: desc,
      cantidad: cant,
      precioUnitario: precio,
      subtotal: cant * precio
    });
  });

  const payload: FacturaDTO = {
    fechaEmision: (document.getElementById("fechaEmision") as HTMLInputElement).value,
    clienteDenominacion,
    condicionIva,
    puntoVentaDescripcion: (document.getElementById("puntoVentaSelect") as HTMLSelectElement).value,
    tipoMonedaCodigoAfip: "ARS",
    importeTotal: recalcularTotal(),
    detalles
  };

  const esEdicion = editNum !== "";
  const url = esEdicion ? `${API_BASE}/facturas/${editNum}` : `${API_BASE}/facturas`;
  const metodo = esEdicion ? "PUT" : "POST";

  try {
    const resp = await fetch(url, {
      method: metodo,
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });
    const res = await leerRespuesta<FacturaDTO>(metodo, url, resp, "Guardar factura");

    if (!res.ok) {
      mostrarAlerta(`Error al guardar factura (${res.status}): ${res.errorMsg}`, "danger");
      return;
    }

    const nro = res.data?.numeroFactura ? ` #${res.data.numeroFactura}` : "";
    const estado = res.data?.estado ? ` | Estado: ${res.data.estado}` : "";
    mostrarAlerta(`${esEdicion ? "Factura actualizada" : "Factura generada"}${nro}${estado}`, "success");
    document.getElementById("panelFormulario")?.classList.add("d-none");
    await listarFacturas(false);
  } catch (err) {
    const msg = err instanceof Error ? err.message : String(err);
    apiLogger(metodo, url, "ERROR", msg);
    mostrarAlerta(`Excepción al guardar factura: ${msg}`, "danger");
  }
}

async function crearClienteRapido(): Promise<void> {
  const nombre = (document.getElementById("nuevoClienteNombre") as HTMLInputElement).value.trim();
  const cuit = (document.getElementById("nuevoClienteCuit") as HTMLInputElement).value.trim();
  const condicionIva =
    (document.getElementById("nuevoClienteCondicionIva") as HTMLSelectElement).value || "Consumidor Final";

  if (!nombre) {
    mostrarAlerta("Ingresá un nombre o razón social para el cliente", "warning");
    return;
  }

  const url = `${API_BASE}/clientes`;
  try {
    const resp = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        denominacion: nombre,
        cuitCuil: cuit || "20000000000",
        condicionIva
      })
    });
    const res = await leerRespuesta<ClienteItem>("POST", url, resp, "Crear cliente");
    if (!res.ok) {
      mostrarAlerta(`Error al crear cliente (${res.status}): ${res.errorMsg}`, "danger");
      return;
    }

    await cargarCatalogos();
    const creado = buscarClientePorDenominacion(nombre);
    if (creado) {
      aplicarClienteSeleccionado(creado, condicionIva);
    } else {
      (document.getElementById("clienteSeleccionadoInput") as HTMLInputElement).value = nombre;
      (document.getElementById("condicionIvaInput") as HTMLInputElement).value = condicionIva;
    }

    (document.getElementById("nuevoClienteNombre") as HTMLInputElement).value = "";
    (document.getElementById("nuevoClienteCuit") as HTMLInputElement).value = "";
    document.getElementById("modalNuevoCliente")?.classList.add("d-none");
    mostrarAlerta(`Cliente "${nombre}" (${condicionIva}) creado y seleccionado`, "success");
  } catch (err) {
    const msg = err instanceof Error ? err.message : String(err);
    apiLogger("POST", url, "ERROR", msg);
    mostrarAlerta(`Excepción al crear cliente: ${msg}`, "danger");
  }
}

async function crearProductoRapido(): Promise<void> {
  const nombre = (document.getElementById("nuevoProductoNombre") as HTMLInputElement).value.trim();
  const precio = parseFloat((document.getElementById("nuevoProductoPrecio") as HTMLInputElement).value) || 0;
  if (!nombre || precio <= 0) {
    mostrarAlerta("Completá el nombre y un precio mayorista/minorista mayor a 0", "warning");
    return;
  }

  const url = `${API_BASE}/productos`;
  try {
    const resp = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ denominacion: nombre, precioVenta: precio })
    });
    const res = await leerRespuesta<ArticuloItem>("POST", url, resp, "Crear producto");
    if (!res.ok) {
      mostrarAlerta(`Error al crear producto (${res.status}): ${res.errorMsg}`, "danger");
      return;
    }

    await cargarCatalogos();
    (document.getElementById("nuevoProductoNombre") as HTMLInputElement).value = "";
    (document.getElementById("nuevoProductoPrecio") as HTMLInputElement).value = "";
    document.getElementById("modalNuevoProducto")?.classList.add("d-none");
    await agregarFilaItem({
      productoDescripcion: nombre,
      cantidad: 1,
      precioUnitario: obtenerPrecioPorLista(precio)
    });
    mostrarAlerta(`Producto "${nombre}" creado en Minorista y Mayorista (-15%)`, "success");
  } catch (err) {
    const msg = err instanceof Error ? err.message : String(err);
    apiLogger("POST", url, "ERROR", msg);
    mostrarAlerta(`Excepción al crear producto: ${msg}`, "danger");
  }
}

async function manejarAccionTabla(ev: Event): Promise<void> {
  const target = ev.target as HTMLElement;
  const btn = target.closest("button[data-accion]") as HTMLButtonElement | null;
  if (!btn) return;

  const accion = btn.getAttribute("data-accion");
  const num = Number(btn.getAttribute("data-num"));
  if (!num) return;

  if (accion === "pdf") {
    if (btn.disabled) return;
    await verPdfFactura(num);
  } else if (accion === "editar") {
    if (btn.disabled) return;
    await abrirFormularioEditar(num);
  } else if (accion === "emitir") {
    if (btn.disabled) return;
    const url = `${API_BASE}/facturas/${num}/emitir`;
    try {
      const resp = await fetch(url, { method: "POST" });
      const res = await leerRespuesta<FacturaDTO>("POST", url, resp, `Emitir factura #${num}`);
      if (!res.ok) {
        mostrarAlerta(`No se pudo emitir la factura #${num} (${res.status}):\n${res.errorMsg}`, "danger");
        return;
      }

      const cae = res.data?.cae ? `Código CAE: ${res.data.cae}` : "CAE: -";
      const vtoCae = res.data?.fechaVencimientoCae
        ? ` | Vto. CAE: ${formatearFechaAR(res.data.fechaVencimientoCae)}`
        : "";
      const obs = res.data?.observaciones ? `\nObs. ARCA: ${res.data.observaciones}` : "";
      mostrarAlerta(`Factura #${num} emitida | ${cae}${vtoCae}${obs}`, "success", true);
      await listarFacturas(false);
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      apiLogger("POST", url, "ERROR", msg);
      mostrarAlerta(`Excepción al emitir factura #${num}: ${msg}`, "danger");
    }
  } else if (accion === "anular") {
    if (btn.disabled) return;
    const confirma = confirm(`¿Seguro que querés anular la factura #${num}?`);
    if (!confirma) return;

    const url = `${API_BASE}/facturas/${num}/anular`;
    try {
      const resp = await fetch(url, { method: "POST" });
      const res = await leerRespuesta<FacturaDTO>("POST", url, resp, `Anular factura #${num}`);
      if (!res.ok) {
        const tipo = res.status === 409 ? "warning" : "danger";
        mostrarAlerta(`No se pudo anular la factura #${num} (${res.status}): ${res.errorMsg}`, tipo);
        return;
      }

      const estado = res.data?.estado ?? "ANULADA";
      mostrarAlerta(`Factura #${num} anulada | Estado: ${estado}`, "warning", true);
      await listarFacturas(false);
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      apiLogger("POST", url, "ERROR", msg);
      mostrarAlerta(`Excepción al anular factura #${num}: ${msg}`, "danger");
    }
  } else if (accion === "eliminar") {
    if (btn.disabled) return;
    const url = `${API_BASE}/facturas/${num}`;
    try {
      const resp = await fetch(url, { method: "DELETE" });
      const res = await leerRespuesta<unknown>("DELETE", url, resp, `Eliminar factura #${num}`);
      if (!res.ok) {
        const tipo = res.status === 409 ? "warning" : "danger";
        mostrarAlerta(`No se pudo eliminar la factura #${num} (${res.status}): ${res.errorMsg}`, tipo);
        return;
      }

      mostrarAlerta(`Factura #${num} eliminada correctamente`, "warning");
      await listarFacturas(false);
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      apiLogger("DELETE", url, "ERROR", msg);
      mostrarAlerta(`Excepción al eliminar factura #${num}: ${msg}`, "danger");
    }
  }
}

document.addEventListener("DOMContentLoaded", async () => {
  document.getElementById("btnBuscar")?.addEventListener("click", () => void listarFacturas(true));
  document.getElementById("btnLimpiar")?.addEventListener("click", () => {
    (document.getElementById("filtroNumero") as HTMLInputElement).value = "";
    (document.getElementById("filtroCliente") as HTMLInputElement).value = "";
    (document.getElementById("filtroCondicionIva") as HTMLSelectElement).value = "";
    void listarFacturas(true);
  });
  document.getElementById("btnNueva")?.addEventListener("click", abrirFormularioNueva);
  document.getElementById("fechaEmision")?.addEventListener("change", sincronizarVistaFechaEmision);
  document.getElementById("btnCancelar")?.addEventListener("click", () => {
    document.getElementById("panelFormulario")?.classList.add("d-none");
    document.getElementById("productoPickerPopover")?.classList.add("d-none");
  });
  document.getElementById("listaPrecioSelect")?.addEventListener("change", () => {
    paginaProductoActual = 1;
    void actualizarPreciosPorLista();
    const popover = document.getElementById("productoPickerPopover");
    if (popover && !popover.classList.contains("d-none")) {
      void renderizarPaginaProductos();
    }
  });
  document.getElementById("btnAgregarItem")?.addEventListener("click", () => void agregarFilaItem());
  document.getElementById("btnGuardar")?.addEventListener("click", () => void guardarFactura());
  document.getElementById("tablaFacturasBody")?.addEventListener("click", (ev) => void manejarAccionTabla(ev));

  document.getElementById("btnToggleClientePicker")?.addEventListener("click", () => {
    const pop = document.getElementById("clientePickerPopover");
    pop?.classList.toggle("d-none");
    paginaClienteActual = 1;
    renderizarPaginaClientes();
  });
  document.getElementById("clienteBuscarTexto")?.addEventListener("input", () => {
    paginaClienteActual = 1;
    renderizarPaginaClientes();
  });
  document.getElementById("btnClientePrev")?.addEventListener("click", () => {
    if (paginaClienteActual > 1) {
      paginaClienteActual--;
      renderizarPaginaClientes();
    }
  });
  document.getElementById("btnClienteNext")?.addEventListener("click", () => {
    paginaClienteActual++;
    renderizarPaginaClientes();
  });
  document.getElementById("btnAbrirNuevoCliente")?.addEventListener("click", () => {
    document.getElementById("clientePickerPopover")?.classList.add("d-none");
    document.getElementById("modalNuevoCliente")?.classList.remove("d-none");
  });

  document.getElementById("btnCerrarNuevoCliente")?.addEventListener("click", () => {
    document.getElementById("modalNuevoCliente")?.classList.add("d-none");
  });
  document.getElementById("btnConfirmarNuevoCliente")?.addEventListener("click", () => void crearClienteRapido());

  document.getElementById("btnCerrarNuevoProducto")?.addEventListener("click", () => {
    document.getElementById("modalNuevoProducto")?.classList.add("d-none");
  });
  document.getElementById("btnConfirmarNuevoProducto")?.addEventListener("click", () => void crearProductoRapido());

  document.getElementById("btnLimpiarLog")?.addEventListener("click", () => {
    const box = document.getElementById("apiLoggerBox");
    if (box) box.innerHTML = "";
  });

  await cargarCatalogos();
  await listarFacturas(true);
});