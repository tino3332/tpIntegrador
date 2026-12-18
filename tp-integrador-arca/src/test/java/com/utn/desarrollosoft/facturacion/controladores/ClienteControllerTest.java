package com.utn.desarrollosoft.facturacion.controladores;

import com.utn.desarrollosoft.facturacion.entidades.Cliente;
import com.utn.desarrollosoft.facturacion.servicios.ClienteService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClienteControllerTest {

    @Test
    void listarFiltraPorDenominacionYDevuelveDatosBasicos() {
        ClienteService service = mock(ClienteService.class);
        Cliente cliente = cliente("Ana", "20123456789");
        when(service.buscarPorDenominacion("Ana")).thenReturn(List.of(cliente));
        ClienteController controller = new ClienteController(service);

        ResponseEntity<List<Map<String, Object>>> response = controller.listar("Ana");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Ana", response.getBody().get(0).get("denominacion"));
        assertEquals("20123456789", response.getBody().get(0).get("cuitCuil"));
        verify(service).buscarPorDenominacion("Ana");
    }

    @Test
    void obtenerPorIdDevuelveClienteONotFound() {
        ClienteService service = mock(ClienteService.class);
        Cliente cliente = cliente("Ana", "20123456789");
        when(service.buscarPorId(1L)).thenReturn(Optional.of(cliente));
        when(service.buscarPorId(2L)).thenReturn(Optional.empty());
        ClienteController controller = new ClienteController(service);

        assertEquals(HttpStatus.OK, controller.obtenerPorId(1L).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, controller.obtenerPorId(2L).getStatusCode());
    }

    @Test
    void crearYActualizarDevuelvenCliente() {
        ClienteService service = mock(ClienteService.class);
        Map<String, String> body = Map.of("denominacion", "Ana");
        Cliente cliente = cliente("Ana", "20123456789");
        when(service.crearDesdePayload(body)).thenReturn(cliente);
        when(service.actualizarDesdePayload(1L, body)).thenReturn(Optional.of(cliente));
        ClienteController controller = new ClienteController(service);

        assertEquals(HttpStatus.CREATED, controller.crear(body).getStatusCode());
        ResponseEntity<Map<String, Object>> actualizacion = controller.actualizar(1L, body);
        assertEquals(HttpStatus.OK, actualizacion.getStatusCode());
        assertEquals("Ana", actualizacion.getBody().get("denominacion"));
    }

    @Test
    void eliminarDevuelveNoContentONotFound() {
        ClienteService service = mock(ClienteService.class);
        when(service.eliminar(1L)).thenReturn(true);
        when(service.eliminar(2L)).thenReturn(false);
        ClienteController controller = new ClienteController(service);

        assertEquals(HttpStatus.NO_CONTENT, controller.eliminar(1L).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, controller.eliminar(2L).getStatusCode());
    }

    private Cliente cliente(String denominacion, String cuitCuil) {
        Cliente cliente = new Cliente();
        cliente.setDenominacion(denominacion);
        cliente.setCuitCuil(cuitCuil);
        return cliente;
    }
}