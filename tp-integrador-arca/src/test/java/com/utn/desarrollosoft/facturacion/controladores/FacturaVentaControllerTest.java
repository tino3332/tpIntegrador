package com.utn.desarrollosoft.facturacion.controladores;

import com.utn.desarrollosoft.facturacion.entidades.dto.FacturaVentaDTO;
import com.utn.desarrollosoft.facturacion.servicios.FacturaVentaService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FacturaVentaControllerTest {

    @Test
    void listarFacturasDevuelvePaginaConValoresPorDefecto() {
        FacturaVentaService service = mock(FacturaVentaService.class);
        FacturaVentaDTO factura = new FacturaVentaDTO();
        when(service.filtrar(null, null, null, null, null, PageRequest.of(0, 5)))
                .thenReturn(new PageImpl<>(List.of(factura), PageRequest.of(0, 5), 11));

        FacturaVentaController controller = new FacturaVentaController(service);

        ResponseEntity<Map<String, Object>> response = controller.getFacturasVenta(
                null, null, null, null, null, 0, 5);

        assertEquals(List.of(factura), response.getBody().get("content"));
        assertEquals(11L, response.getBody().get("totalElements"));
        assertEquals(3, response.getBody().get("totalPages"));
        assertEquals(0, response.getBody().get("number"));
        verify(service).filtrar(null, null, null, null, null, PageRequest.of(0, 5));
    }

    @Test
    void eliminarFacturaDevuelveNoContentSiSeElimina() {
        FacturaVentaService service = mock(FacturaVentaService.class);
        when(service.eliminar(123L)).thenReturn(true);

        FacturaVentaController controller = new FacturaVentaController(service);

        ResponseEntity<Void> response = controller.eliminarFactura(123L);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
    }

    @Test
    void eliminarFacturaDevuelveNotFoundSiNoExiste() {
        FacturaVentaService service = mock(FacturaVentaService.class);
        when(service.eliminar(123L)).thenReturn(false);

        FacturaVentaController controller = new FacturaVentaController(service);

        ResponseEntity<Void> response = controller.eliminarFactura(123L);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void eliminarFacturaDevuelveConflictSiEstaEmitida() {
        FacturaVentaService service = mock(FacturaVentaService.class);
        when(service.eliminar(123L)).thenThrow(
                new IllegalStateException("No se puede eliminar una factura ya emitida"));

        FacturaVentaController controller = new FacturaVentaController(service);

        ResponseEntity<Void> response = controller.eliminarFactura(123L);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    }
}