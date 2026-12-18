package com.utn.desarrollosoft.facturacion.servicios;

import com.utn.desarrollosoft.facturacion.entidades.Cliente;
import com.utn.desarrollosoft.facturacion.entidades.CondicionIva;
import com.utn.desarrollosoft.facturacion.entidades.FacturaVenta;
import com.utn.desarrollosoft.facturacion.entidades.FacturaVentaDetalle;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecioArticulo;
import com.utn.desarrollosoft.facturacion.entidades.PuntoVenta;
import com.utn.desarrollosoft.facturacion.entidades.TipoMoneda;
import com.utn.desarrollosoft.facturacion.entidades.Usuario;
import com.utn.desarrollosoft.facturacion.entidades.dto.FacturaVentaDTO;
import com.utn.desarrollosoft.facturacion.entidades.dto.FacturaVentaDetalleDTO;
import com.utn.desarrollosoft.facturacion.repositorios.CondicionIvaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.FacturaVentaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.ListaPrecioArticuloRepository;
import com.utn.desarrollosoft.facturacion.repositorios.PuntoVentaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.TipoMonedaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class FacturaVentaService {

    private final FacturaVentaRepository facturaVentaRepository;
    private final ClienteService clienteService;
    private final CondicionIvaRepository condicionIvaRepository;
    private final PuntoVentaRepository puntoVentaRepository;
    private final TipoMonedaRepository tipoMonedaRepository;
    private final ListaPrecioArticuloRepository listaPrecioArticuloRepository;
    private final UsuarioRepository usuarioRepository;
    private final ArcaFacturacionService arcaFacturacionService;

    @Transactional(readOnly = true)
    public Page<FacturaVentaDTO> filtrar(Long numeroFactura, String clienteDenominacion,
                                         String condicionIva, Date fechaDesde, Date fechaHasta,
                                         Pageable pageable) {
        return facturaVentaRepository.buscarFiltradas(
                        numeroFactura,
                        clienteDenominacion == null || clienteDenominacion.isBlank() ? null : clienteDenominacion,
                        condicionIva == null || condicionIva.isBlank() ? null : condicionIva,
                        fechaDesde,
                        fechaHasta,
                        pageable)
                .map(this::toDTO);
    }

    @Transactional(readOnly = true)
    public Optional<FacturaVentaDTO> buscarPorNumero(Long numeroFactura) {
        return facturaVentaRepository.findByNumero(numeroFactura).map(this::toDTO);
    }

    @Transactional
    public FacturaVentaDTO guardar(FacturaVentaDTO dto) {
        FacturaVenta entidad = new FacturaVenta();
        mapearDesdeDTO(dto, entidad, true);
        FacturaVenta guardada = facturaVentaRepository.save(entidad);
        return toDTO(guardada);
    }

    @Transactional
    public Optional<FacturaVentaDTO> actualizar(Long numeroFactura, FacturaVentaDTO dto) {
        return facturaVentaRepository.findByNumero(numeroFactura).map(existente -> {
            if ("EMITIDA".equalsIgnoreCase(existente.getEstado())) {
                throw new IllegalStateException("No se puede editar una factura ya emitida");
            }
            mapearDesdeDTO(dto, existente, false);
            existente.setNumero(numeroFactura);
            return toDTO(facturaVentaRepository.save(existente));
        });
    }

    @Transactional
    public boolean eliminar(Long numeroFactura) {
        return facturaVentaRepository.findByNumero(numeroFactura).map(factura -> {
            if ("EMITIDA".equalsIgnoreCase(factura.getEstado())) {
                throw new IllegalStateException("No se puede eliminar una factura ya emitida");
            }
            facturaVentaRepository.delete(factura);
            return true;
        }).orElse(false);
    }

    @Transactional
    public Optional<FacturaVentaDTO> emitir(Long numeroFactura) {
        return facturaVentaRepository.findByNumero(numeroFactura).map(factura -> {
            if ("EMITIDA".equalsIgnoreCase(factura.getEstado()) && factura.getCae() != null) {
                return toDTO(factura);
            }
            int ptoVta = factura.getPuntoVenta() != null ? factura.getPuntoVenta().getNumero() : 2;
            String condIvaNombre = factura.getCondicionIva() != null
                    && factura.getCondicionIva().getDenominacion() != null
                    ? factura.getCondicionIva().getDenominacion().toLowerCase(Locale.ROOT)
                    : "";
            int cbteTipo;
            if (condIvaNombre.contains("responsable inscripto")) {
                cbteTipo = 1;
            } else if (condIvaNombre.contains("consumidor final") || condIvaNombre.contains("exento")) {
                cbteTipo = 6;
            } else {
                cbteTipo = 11;
            }

            String docLimpio = factura.getCliente() != null && factura.getCliente().getCuitCuil() != null
                    ? factura.getCliente().getCuitCuil().replaceAll("\\D", "")
                    : "";
            int docTipo;
            long docNro;
            if (cbteTipo == 1) {
                docTipo = 80;
                docNro = docLimpio.length() == 11 ? Long.parseLong(docLimpio) : 0L;
            } else if (docLimpio.length() == 11) {
                docTipo = docLimpio.startsWith("20") || docLimpio.startsWith("23")
                        || docLimpio.startsWith("24") || docLimpio.startsWith("27")
                        ? 86
                        : 80;
                docNro = Long.parseLong(docLimpio);
            } else if (docLimpio.length() >= 7 && docLimpio.length() <= 8) {
                docTipo = 96;
                docNro = Long.parseLong(docLimpio);
            } else {
                docTipo = 99;
                docNro = 0L;
            }

            double total = factura.getImporteTotal();
            Integer condIvaId = factura.getCondicionIva() != null
                    && factura.getCondicionIva().getCodigoAfip() > 0
                    ? factura.getCondicionIva().getCodigoAfip()
                    : 5;
            ArcaFacturacionService.ResultadoEmisionArca resArca = arcaFacturacionService.autorizarFactura(
                    ptoVta, cbteTipo, docTipo, docNro, factura.getFechaEmision(), total, condIvaId);

            Date ahora = new Date();
            factura.setEstado("EMITIDA");
            factura.setCae(resArca.cae());
            factura.setCaeFechaVencimiento(parseFechaCae(resArca.fechaVencimientoCae()));
            factura.setResultadoAfip(resArca.resultado());
            factura.setMotivoRechazo(null);
            factura.setFechaModificacion(ahora);

            return toDTO(facturaVentaRepository.save(factura));
        });
    }

    @Transactional
    public Optional<FacturaVentaDTO> anular(Long numeroFactura) {
        return facturaVentaRepository.findByNumero(numeroFactura).map(factura -> {
            if (!"EMITIDA".equalsIgnoreCase(factura.getEstado())) {
                throw new IllegalStateException("Solo se puede anular una factura emitida");
            }
            factura.setEstado("ANULADA");
            factura.setFechaModificacion(new Date());
            return toDTO(facturaVentaRepository.save(factura));
        });
    }

    private Date parseFechaCae(String fecha) {
        if (fecha == null || fecha.isBlank()) {
            return null;
        }
        return Date.from(LocalDate.parse(fecha, DateTimeFormatter.BASIC_ISO_DATE)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant());
    }

    private void mapearDesdeDTO(FacturaVentaDTO dto, FacturaVenta entidad, boolean esNueva) {
        Date ahora = new Date();
        Usuario usuario = usuarioRepository.findByUsuario("admin")
                .orElseThrow(() -> new IllegalStateException("No existe usuario admin inicializado"));

        if (esNueva) {
            long siguiente = facturaVentaRepository.findAll().stream()
                    .mapToLong(f -> f.getNumero() != null ? f.getNumero() : 1000L)
                    .max()
                    .orElse(1001L) + 1;
            entidad.setNumero(dto.getNumeroFactura() != null ? dto.getNumeroFactura() : siguiente);
            entidad.setFechaAlta(ahora);
            entidad.setUsuarioCarga(usuario);
            entidad.setEstado(dto.getEstado() != null && !dto.getEstado().isBlank() ? dto.getEstado() : "BORRADOR");
        } else if (dto.getEstado() != null && !dto.getEstado().isBlank()) {
            entidad.setEstado(dto.getEstado());
        }

        entidad.setFechaModificacion(ahora);
        entidad.setUsuarioModificacion(usuario);
        entidad.setFechaEmision(dto.getFechaEmision() != null ? dto.getFechaEmision() : ahora);

        String condicionIvaNombre = dto.getCondicionIva() != null
                ? dto.getCondicionIva().trim()
                : "IVA Responsable Inscripto";
        if (dto.getClienteDenominacion() != null && !dto.getClienteDenominacion().isBlank()) {
            Cliente cliente = clienteService.buscarPorDenominacion(dto.getClienteDenominacion())
                    .stream().findFirst()
                    .orElseGet(() -> clienteService.listarTodos().stream().findFirst().orElse(null));
            entidad.setCliente(cliente);
            if (cliente != null && cliente.getCondicionIva() != null
                    && cliente.getCondicionIva().getDenominacion() != null
                    && !cliente.getCondicionIva().getDenominacion().isBlank()) {
                condicionIvaNombre = cliente.getCondicionIva().getDenominacion().trim();
            }
        }

        CondicionIva cond = condicionIvaRepository.findByDenominacionIgnoreCase(condicionIvaNombre)
                .orElseGet(() -> condicionIvaRepository.findAll().stream().findFirst()
                        .orElseThrow(() -> new IllegalStateException("No hay CondicionIva cargada")));
        entidad.setCondicionIva(cond);

        PuntoVenta pv = puntoVentaRepository.findAll().stream()
                .filter(p -> dto.getPuntoVentaDescripcion() != null &&
                        p.getDescripcion() != null &&
                        p.getDescripcion().toLowerCase().contains(dto.getPuntoVentaDescripcion().trim().toLowerCase()))
                .findFirst()
                .orElseGet(() -> puntoVentaRepository.findAll().stream().findFirst()
                        .orElseThrow(() -> new IllegalStateException("No hay PuntoVenta cargado")));
        entidad.setPuntoVenta(pv);

        TipoMoneda moneda = tipoMonedaRepository.findByCodigoAfip(
                        dto.getTipoMonedaCodigoAfip() != null ? dto.getTipoMonedaCodigoAfip() : "ARS")
                .orElseGet(() -> tipoMonedaRepository.findAll().stream().findFirst()
                        .orElseThrow(() -> new IllegalStateException("No hay TipoMoneda cargado")));
        entidad.setTipoMoneda(moneda);

        ListaPrecioArticulo lpaDefault = listaPrecioArticuloRepository.findAll().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("No hay ListaPrecioArticulo cargada"));

        entidad.getDetalles().clear();
        double total = 0.0;
        List<FacturaVentaDetalleDTO> detallesDto = dto.getDetalles() != null ? dto.getDetalles() : new ArrayList<>();
        for (FacturaVentaDetalleDTO dDto : detallesDto) {
            double cant = dDto.getCantidad() != null ? dDto.getCantidad() : 0.0;
            double precio = dDto.getPrecioUnitario() != null ? dDto.getPrecioUnitario() : 0.0;
            double sub = cant * precio;
            total += sub;

            FacturaVentaDetalle det = new FacturaVentaDetalle();
            det.setFactura(entidad);
            ListaPrecioArticulo lpa = lpaDefault;
            if (dDto.getProductoDescripcion() != null && !dDto.getProductoDescripcion().isBlank()) {
                lpa = listaPrecioArticuloRepository
                        .findByArticulo_DenominacionContainingIgnoreCase(dDto.getProductoDescripcion().trim())
                        .stream().findFirst().orElse(lpaDefault);
            }
            det.setListaPrecioArticulo(lpa);
            det.setDescripcion(dDto.getProductoDescripcion() != null && !dDto.getProductoDescripcion().isBlank()
                    ? dDto.getProductoDescripcion()
                    : lpa.getArticulo().getDenominacion());
            det.setCantidad(cant);
            det.setPrecioUnitario(precio);
            det.setImporteNeto(sub);
            det.setImporteSubtotal(sub);
            entidad.getDetalles().add(det);
        }

        entidad.setImporteTotal(total);
        entidad.setImporteSaldo(Math.max(0.0, total - entidad.getImporteCobrado()));
    }

    private FacturaVentaDTO toDTO(FacturaVenta entidad) {
        FacturaVentaDTO dto = new FacturaVentaDTO();
        dto.setNumeroFactura(entidad.getNumero());
        dto.setFechaEmision(entidad.getFechaEmision());
        dto.setClienteDenominacion(entidad.getCliente() != null ? entidad.getCliente().getDenominacion() : "Sin Cliente");
        dto.setCondicionIva(entidad.getCondicionIva() != null ? entidad.getCondicionIva().getDenominacion() : "");
        dto.setPuntoVentaDescripcion(entidad.getPuntoVenta() != null ? entidad.getPuntoVenta().getDescripcion() : "");
        dto.setTipoMonedaCodigoAfip(entidad.getTipoMoneda() != null ? entidad.getTipoMoneda().getCodigoAfip() : "ARS");
        dto.setEstado(entidad.getEstado());
        dto.setCae(entidad.getCae());
        dto.setCaeFechaVencimiento(entidad.getCaeFechaVencimiento());
        dto.setResultadoAfip(entidad.getResultadoAfip());
        dto.setMotivoRechazo(entidad.getMotivoRechazo());
        dto.setImporteTotal(entidad.getImporteTotal());

        List<FacturaVentaDetalleDTO> detDtos = new ArrayList<>();
        if (entidad.getDetalles() != null) {
            for (FacturaVentaDetalle d : entidad.getDetalles()) {
                FacturaVentaDetalleDTO dDto = new FacturaVentaDetalleDTO(
                        d.getId(),
                        d.getDescripcion(),
                        (int) Math.round(d.getCantidad()),
                        d.getPrecioUnitario()
                );
                dDto.setSubtotal(d.getImporteSubtotal());
                detDtos.add(dDto);
            }
        }
        dto.setDetalles(detDtos);
        return dto;
    }
}