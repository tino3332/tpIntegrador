package com.utn.desarrollosoft.facturacion.controladores;

import com.utn.desarrollosoft.facturacion.entidades.Articulo;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecio;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecioArticulo;
import com.utn.desarrollosoft.facturacion.entidades.Marca;
import com.utn.desarrollosoft.facturacion.entidades.Rubro;
import com.utn.desarrollosoft.facturacion.entidades.Usuario;
import com.utn.desarrollosoft.facturacion.repositorios.CondicionIvaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.ListaPrecioArticuloRepository;
import com.utn.desarrollosoft.facturacion.repositorios.PuntoVentaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.TipoMonedaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.UsuarioRepository;
import com.utn.desarrollosoft.facturacion.servicios.ClienteService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@CrossOrigin(origins = "*", allowedHeaders = "*")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CatalogoController {

    private final ClienteService clienteService;
    private final CondicionIvaRepository condicionIvaRepository;
    private final PuntoVentaRepository puntoVentaRepository;
    private final TipoMonedaRepository tipoMonedaRepository;
    private final ListaPrecioArticuloRepository listaPrecioArticuloRepository;
    private final UsuarioRepository usuarioRepository;
    private final EntityManager entityManager;

    @GetMapping("/catalogos")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> obtenerCatalogos() {
        Map<String, Object> data = new LinkedHashMap<>();

        List<Map<String, Object>> clientes = clienteService.listarTodos().stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("denominacion", c.getDenominacion());
            m.put("cuitCuil", c.getCuitCuil());
            m.put("condicionIva", c.getCondicionIva() != null
                    ? c.getCondicionIva().getDenominacion()
                    : "Consumidor Final");
            return m;
        }).collect(Collectors.toList());

        List<Map<String, Object>> condicionesIva = condicionIvaRepository.findAll().stream().map(ci -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", ci.getId());
            m.put("codigoAfip", ci.getCodigoAfip());
            m.put("denominacion", ci.getDenominacion());
            return m;
        }).collect(Collectors.toList());

        List<Map<String, Object>> puntosVenta = puntoVentaRepository.findAll().stream().map(pv -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", pv.getId());
            m.put("numero", pv.getNumero());
            m.put("descripcion", pv.getDescripcion());
            return m;
        }).collect(Collectors.toList());

        List<Map<String, Object>> monedas = tipoMonedaRepository.findAll().stream().map(tm -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", tm.getId());
            m.put("codigoAfip", tm.getCodigoAfip());
            m.put("denominacion", tm.getDenominacion());
            m.put("simbolo", tm.getSimbolo());
            return m;
        }).collect(Collectors.toList());

        data.put("clientes", clientes);
        data.put("condicionesIva", condicionesIva);
        data.put("puntosVenta", puntosVenta);
        data.put("monedas", monedas);
        data.put("articulos", List.of());

        return ResponseEntity.ok(data);
    }

    @GetMapping("/productos")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> obtenerProductos(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "8") int size,
            @RequestParam(required = false) String listaPrecio,
            @RequestParam(required = false) String q) {
        Pageable pageable = PageRequest.of(page, size);
        Long listaPrecioId = parseListaPrecioId(listaPrecio);
        String listaPrecioNombre = listaPrecioId == null && listaPrecio != null && !listaPrecio.isBlank()
                ? listaPrecio.trim()
                : null;
        String busqueda = q == null || q.isBlank() ? null : q.trim();

        Page<ListaPrecioArticulo> pagina = listaPrecioArticuloRepository.buscarProductos(
                listaPrecioId, listaPrecioNombre, busqueda, pageable);
        List<Map<String, Object>> productos = pagina.getContent().stream().map(lpa -> {
            Map<String, Object> producto = new LinkedHashMap<>();
            producto.put("id", lpa.getId());
            producto.put("codigo", lpa.getArticulo().getCodigo());
            producto.put("denominacion", lpa.getArticulo().getDenominacion());
            producto.put("precioVenta", lpa.getPrecioVenta());
            producto.put("listaPrecio", lpa.getListaPrecio() != null
                    ? lpa.getListaPrecio().getDenominacion()
                    : "Minorista");
            return producto;
        }).collect(Collectors.toList());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("content", productos);
        response.put("totalElements", pagina.getTotalElements());
        response.put("totalPages", pagina.getTotalPages());
        response.put("number", pagina.getNumber());
        return ResponseEntity.ok(response);
    }

    private Long parseListaPrecioId(String listaPrecio) {
        if (listaPrecio == null || listaPrecio.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(listaPrecio.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @PostMapping("/productos")
    @Transactional
    public ResponseEntity<Map<String, Object>> crearProducto(@RequestBody Map<String, Object> body) {
        Date ahora = new Date();
        Usuario admin = usuarioRepository.findByUsuario("admin").orElseThrow();

        String denominacion = String.valueOf(body.get("denominacion"));
        double precioBase = Double.parseDouble(String.valueOf(body.get("precioVenta")));

        Marca marca = entityManager.createQuery("SELECT m FROM Marca m", Marca.class)
                .getResultStream()
                .findFirst()
                .orElseThrow();
        Rubro rubro = entityManager.createQuery("SELECT r FROM Rubro r", Rubro.class)
                .getResultStream()
                .findFirst()
                .orElseThrow();
        List<ListaPrecio> listas = entityManager
                .createQuery("SELECT lp FROM ListaPrecio lp", ListaPrecio.class)
                .getResultList();

        Articulo articulo = new Articulo();
        articulo.setCodigo("PROD-" + (listaPrecioArticuloRepository.count() + 1));
        articulo.setDenominacion(denominacion);
        articulo.setMarca(marca);
        articulo.setRubro(rubro);
        articulo.setFechaAlta(ahora);
        articulo.setFechaModificacion(ahora);
        articulo.setUsuarioCarga(admin);
        articulo.setUsuarioModificacion(admin);
        entityManager.persist(articulo);

        ListaPrecioArticulo creadoMin = null;
        for (ListaPrecio listaPrecio : listas) {
            boolean esMayorista = "Mayorista".equalsIgnoreCase(listaPrecio.getDenominacion());
            double precioFinal = esMayorista
                    ? Math.round((precioBase * 0.85) * 100.0) / 100.0
                    : Math.round(precioBase * 100.0) / 100.0;

            ListaPrecioArticulo listaPrecioArticulo = new ListaPrecioArticulo();
            listaPrecioArticulo.setListaPrecio(listaPrecio);
            listaPrecioArticulo.setArticulo(articulo);
            listaPrecioArticulo.setPrecioVenta(precioFinal);
            listaPrecioArticulo.setFechaAlta(ahora);
            listaPrecioArticulo.setFechaModificacion(ahora);
            listaPrecioArticulo.setUsuarioCarga(admin);
            listaPrecioArticulo.setUsuarioModificacion(admin);
            listaPrecioArticulo = listaPrecioArticuloRepository.save(listaPrecioArticulo);
            if (!esMayorista) {
                creadoMin = listaPrecioArticulo;
            }
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", creadoMin != null ? creadoMin.getId() : null);
        response.put("denominacion", articulo.getDenominacion());
        response.put("precioVenta", precioBase);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}