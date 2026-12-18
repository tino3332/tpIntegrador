package com.utn.desarrollosoft.facturacion.controladores;

import com.utn.desarrollosoft.facturacion.entidades.dto.FacturaVentaDTO;
import com.utn.desarrollosoft.facturacion.servicios.FacturaVentaService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

@CrossOrigin(origins = "*", allowedHeaders = "*")
@RestController
@RequestMapping("/api/facturas")
@RequiredArgsConstructor
public class FacturaVentaController {

    private final FacturaVentaService facturaVentaService;

    @GetMapping
    public ResponseEntity<Map<String, Object>> getFacturasVenta(
            @RequestParam(required = false) Long numeroFactura,
            @RequestParam(required = false) String clienteDenominacion,
            @RequestParam(required = false) String condicionIva,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") Date fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") Date fechaHasta,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size) {

        Pageable pageable = PageRequest.of(page, size);
        Page<FacturaVentaDTO> facturas = facturaVentaService.filtrar(
                numeroFactura, clienteDenominacion, condicionIva, fechaDesde, fechaHasta, pageable);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("content", facturas.getContent());
        response.put("totalElements", facturas.getTotalElements());
        response.put("totalPages", facturas.getTotalPages());
        response.put("number", facturas.getNumber());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{numeroFactura}")
    public ResponseEntity<FacturaVentaDTO> getFacturaPorNumero(@PathVariable Long numeroFactura) {
        return facturaVentaService.buscarPorNumero(numeroFactura)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<FacturaVentaDTO> crearFactura(@RequestBody FacturaVentaDTO factura) {
        FacturaVentaDTO creada = facturaVentaService.guardar(factura);
        return ResponseEntity.status(HttpStatus.CREATED).body(creada);
    }

    @PutMapping("/{numeroFactura}")
    public ResponseEntity<FacturaVentaDTO> actualizarFactura(
            @PathVariable Long numeroFactura,
            @RequestBody FacturaVentaDTO factura) {
        return facturaVentaService.actualizar(numeroFactura, factura)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{numeroFactura}")
    public ResponseEntity<Void> eliminarFactura(@PathVariable Long numeroFactura) {
        try {
            boolean eliminada = facturaVentaService.eliminar(numeroFactura);
            return eliminada ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
    }

    @PostMapping("/{numeroFactura}/emitir")
    public ResponseEntity<FacturaVentaDTO> emitirFactura(@PathVariable Long numeroFactura) {
        return facturaVentaService.emitir(numeroFactura)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{numeroFactura}/anular")
    public ResponseEntity<FacturaVentaDTO> anularFactura(@PathVariable Long numeroFactura) {
        try {
            return facturaVentaService.anular(numeroFactura)
                    .map(ResponseEntity::ok)
                    .orElse(ResponseEntity.notFound().build());
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
    }
}