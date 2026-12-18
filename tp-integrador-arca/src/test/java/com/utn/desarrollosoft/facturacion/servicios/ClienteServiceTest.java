package com.utn.desarrollosoft.facturacion.servicios;

import com.utn.desarrollosoft.facturacion.entidades.Cliente;
import com.utn.desarrollosoft.facturacion.entidades.CondicionIva;
import com.utn.desarrollosoft.facturacion.entidades.Contacto;
import com.utn.desarrollosoft.facturacion.entidades.Domicilio;
import com.utn.desarrollosoft.facturacion.entidades.Usuario;
import com.utn.desarrollosoft.facturacion.repositorios.ClienteRepository;
import com.utn.desarrollosoft.facturacion.repositorios.CondicionIvaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.UsuarioRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClienteServiceTest {

    @Test
    void crearDesdePayloadCompletaDatosPorDefectoYAuditoria() {
        ClienteRepository clienteRepository = mock(ClienteRepository.class);
        CondicionIvaRepository condicionIvaRepository = mock(CondicionIvaRepository.class);
        UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
        Usuario admin = new Usuario();
        CondicionIva consumidorFinal = new CondicionIva();
        consumidorFinal.setDenominacion("Consumidor Final");
        when(usuarioRepository.findByUsuario("admin")).thenReturn(Optional.of(admin));
        when(condicionIvaRepository.findByDenominacionIgnoreCase("Consumidor Final"))
                .thenReturn(Optional.of(consumidorFinal));
        when(clienteRepository.save(org.mockito.ArgumentMatchers.any(Cliente.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ClienteService service = new ClienteService(clienteRepository, condicionIvaRepository, usuarioRepository);

        Cliente cliente = service.crearDesdePayload(Map.of("denominacion", "Cliente de prueba"));

        assertEquals("Cliente de prueba", cliente.getDenominacion());
        assertEquals("20000000000", cliente.getCuitCuil());
        assertEquals("Consumidor Final", cliente.getCondicionIva().getDenominacion());
        assertEquals("sin-email@ejemplo.com", cliente.getContacto().getEmail());
        assertEquals("Sin Calle", cliente.getDomicilio().getNombreCalle());
        assertSame(admin, cliente.getUsuarioCarga());
        assertSame(admin, cliente.getUsuarioModificacion());
        assertEquals(cliente.getFechaAlta(), cliente.getFechaModificacion());
        verify(clienteRepository).save(cliente);
    }

    @Test
    void crearDesdePayloadGuardaCondicionIvaRecibida() {
        ClienteRepository clienteRepository = mock(ClienteRepository.class);
        CondicionIvaRepository condicionIvaRepository = mock(CondicionIvaRepository.class);
        UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
        CondicionIva condicionIva = new CondicionIva();
        condicionIva.setDenominacion("IVA Responsable Inscripto");
        when(usuarioRepository.findByUsuario("admin")).thenReturn(Optional.of(new Usuario()));
        when(condicionIvaRepository.findByDenominacionIgnoreCase("IVA Responsable Inscripto"))
                .thenReturn(Optional.of(condicionIva));
        when(clienteRepository.save(org.mockito.ArgumentMatchers.any(Cliente.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ClienteService service = new ClienteService(clienteRepository, condicionIvaRepository, usuarioRepository);

        Cliente cliente = service.crearDesdePayload(Map.of(
                "denominacion", "Cliente de prueba",
                "condicionIva", "IVA Responsable Inscripto"
        ));

        assertEquals("IVA Responsable Inscripto", cliente.getCondicionIva().getDenominacion());
    }

    @Test
    void crearDesdePayloadUsaConsumidorFinalCuandoCondicionIvaEstaEnBlanco() {
        ClienteRepository clienteRepository = mock(ClienteRepository.class);
        CondicionIvaRepository condicionIvaRepository = mock(CondicionIvaRepository.class);
        UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
        CondicionIva condicionIva = new CondicionIva();
        condicionIva.setDenominacion("Consumidor Final");
        when(usuarioRepository.findByUsuario("admin")).thenReturn(Optional.of(new Usuario()));
        when(condicionIvaRepository.findByDenominacionIgnoreCase("Consumidor Final"))
                .thenReturn(Optional.of(condicionIva));
        when(clienteRepository.save(org.mockito.ArgumentMatchers.any(Cliente.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ClienteService service = new ClienteService(clienteRepository, condicionIvaRepository, usuarioRepository);

        Cliente cliente = service.crearDesdePayload(Map.of(
                "denominacion", "Cliente de prueba",
                "condicionIva", "  "
        ));

        assertEquals("Consumidor Final", cliente.getCondicionIva().getDenominacion());
    }

    @Test
    void buscarPorDenominacionIgnoraTextoVacioYRecortaElTermino() {
        ClienteRepository clienteRepository = mock(ClienteRepository.class);
        CondicionIvaRepository condicionIvaRepository = mock(CondicionIvaRepository.class);
        UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
        Cliente cliente = new Cliente();
        when(clienteRepository.findAll()).thenReturn(List.of(cliente));
        when(clienteRepository.findByDenominacionContainingIgnoreCase("Acme"))
                .thenReturn(List.of(cliente));
        ClienteService service = new ClienteService(clienteRepository, condicionIvaRepository, usuarioRepository);

        assertEquals(List.of(cliente), service.buscarPorDenominacion("  "));
        assertEquals(List.of(cliente), service.buscarPorDenominacion(" Acme "));

        verify(clienteRepository).findAll();
        verify(clienteRepository).findByDenominacionContainingIgnoreCase("Acme");
    }

    @Test
    void actualizarDesdePayloadModificaCamposYAuditoria() {
        ClienteRepository clienteRepository = mock(ClienteRepository.class);
        CondicionIvaRepository condicionIvaRepository = mock(CondicionIvaRepository.class);
        UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
        Usuario admin = new Usuario();
        Contacto contacto = new Contacto();
        Domicilio domicilio = new Domicilio();
        Cliente cliente = new Cliente();
        cliente.setContacto(contacto);
        cliente.setDomicilio(domicilio);
        when(clienteRepository.findById(4L)).thenReturn(Optional.of(cliente));
        when(usuarioRepository.findByUsuario("admin")).thenReturn(Optional.of(admin));
        when(clienteRepository.save(cliente)).thenReturn(cliente);
        ClienteService service = new ClienteService(clienteRepository, condicionIvaRepository, usuarioRepository);

        Optional<Cliente> actualizado = service.actualizarDesdePayload(4L, Map.of(
                "denominacion", "Nombre actualizado",
                "cuitCuil", "20123456789",
                "email", "cliente@ejemplo.com",
                "calle", "Calle Nueva"
        ));

        assertTrue(actualizado.isPresent());
        assertEquals("Nombre actualizado", cliente.getDenominacion());
        assertEquals("20123456789", cliente.getCuitCuil());
        assertEquals("cliente@ejemplo.com", contacto.getEmail());
        assertEquals("Calle Nueva", domicilio.getNombreCalle());
        assertSame(admin, cliente.getUsuarioModificacion());
        verify(clienteRepository).save(cliente);
    }

    @Test
    void eliminarIndicaSiElClienteExistia() {
        ClienteRepository clienteRepository = mock(ClienteRepository.class);
        CondicionIvaRepository condicionIvaRepository = mock(CondicionIvaRepository.class);
        UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
        Cliente cliente = new Cliente();
        when(clienteRepository.findById(4L)).thenReturn(Optional.of(cliente));
        when(clienteRepository.findById(5L)).thenReturn(Optional.empty());
        ClienteService service = new ClienteService(clienteRepository, condicionIvaRepository, usuarioRepository);

        assertTrue(service.eliminar(4L));
        assertFalse(service.eliminar(5L));
        verify(clienteRepository).delete(cliente);
        verify(clienteRepository, never()).delete(org.mockito.ArgumentMatchers.argThat(c -> c != cliente));
    }
}