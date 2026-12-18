package com.utn.desarrollosoft.facturacion.servicios;

import com.utn.desarrollosoft.facturacion.entidades.Cliente;
import com.utn.desarrollosoft.facturacion.entidades.CondicionIva;
import com.utn.desarrollosoft.facturacion.entidades.FacturaVenta;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecioArticulo;
import com.utn.desarrollosoft.facturacion.entidades.PuntoVenta;
import com.utn.desarrollosoft.facturacion.entidades.TipoMoneda;
import com.utn.desarrollosoft.facturacion.entidades.Usuario;
import com.utn.desarrollosoft.facturacion.entidades.dto.FacturaVentaDTO;
import com.utn.desarrollosoft.facturacion.repositorios.CondicionIvaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.FacturaVentaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.ListaPrecioArticuloRepository;
import com.utn.desarrollosoft.facturacion.repositorios.PuntoVentaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.TipoMonedaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FacturaVentaServiceTest {

    @Test
    void filtrarOmiteFiltrosDeTextoVaciosYConservaLaPaginacion() {
        FacturaVentaRepository facturaRepository = mock(FacturaVentaRepository.class);
        PageRequest pageable = PageRequest.of(0, 5);
        when(facturaRepository.buscarFiltradas(null, null, null, null, null, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));
        FacturaVentaService service = new FacturaVentaService(
                facturaRepository, null, null, null, null, null, null, null);

        service.filtrar(null, "  ", "", null, null, pageable);

        verify(facturaRepository).buscarFiltradas(null, null, null, null, null, pageable);
    }

    @Test
    void guardarBuscaClienteConServicioYUsaPrimerClienteComoAlternativa() {
        FacturaVentaRepository facturaRepository = mock(FacturaVentaRepository.class);
        ClienteService clienteService = mock(ClienteService.class);
        CondicionIvaRepository condicionIvaRepository = mock(CondicionIvaRepository.class);
        PuntoVentaRepository puntoVentaRepository = mock(PuntoVentaRepository.class);
        TipoMonedaRepository tipoMonedaRepository = mock(TipoMonedaRepository.class);
        ListaPrecioArticuloRepository listaPrecioArticuloRepository = mock(ListaPrecioArticuloRepository.class);
        UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);

        Cliente cliente = new Cliente();
        cliente.setDenominacion("Cliente alternativo");
        CondicionIva condicionIvaCliente = new CondicionIva();
        condicionIvaCliente.setDenominacion("IVA Exento");
        cliente.setCondicionIva(condicionIvaCliente);
        when(clienteService.buscarPorDenominacion("Cliente solicitado")).thenReturn(List.of());
        when(clienteService.listarTodos()).thenReturn(List.of(cliente));

        Usuario admin = new Usuario();
        when(usuarioRepository.findByUsuario("admin")).thenReturn(Optional.of(admin));
        when(facturaRepository.findAll()).thenReturn(List.of());
        when(facturaRepository.save(any(FacturaVenta.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CondicionIva condicionIva = new CondicionIva();
        condicionIva.setDenominacion("IVA Responsable Inscripto");
        when(condicionIvaRepository.findByDenominacionIgnoreCase("IVA Responsable Inscripto"))
                .thenReturn(Optional.of(condicionIva));
        when(condicionIvaRepository.findByDenominacionIgnoreCase("IVA Exento"))
                .thenReturn(Optional.of(condicionIvaCliente));
        PuntoVenta puntoVenta = new PuntoVenta();
        when(puntoVentaRepository.findAll()).thenReturn(List.of(puntoVenta));
        TipoMoneda moneda = new TipoMoneda();
        when(tipoMonedaRepository.findByCodigoAfip("ARS")).thenReturn(Optional.of(moneda));
        when(listaPrecioArticuloRepository.findAll()).thenReturn(List.of(new ListaPrecioArticulo()));

        FacturaVentaService service = new FacturaVentaService(
                facturaRepository, clienteService, condicionIvaRepository, puntoVentaRepository,
                tipoMonedaRepository, listaPrecioArticuloRepository, usuarioRepository, null);
        FacturaVentaDTO dto = new FacturaVentaDTO();
        dto.setClienteDenominacion("Cliente solicitado");
        dto.setCondicionIva("IVA Responsable Inscripto");

        FacturaVentaDTO resultado = service.guardar(dto);

        assertEquals("Cliente alternativo", resultado.getClienteDenominacion());
        assertEquals("IVA Exento", resultado.getCondicionIva());
        verify(clienteService).buscarPorDenominacion("Cliente solicitado");
        verify(clienteService).listarTodos();

        CondicionIva condicionIvaEnBlanco = new CondicionIva();
        condicionIvaEnBlanco.setDenominacion("  ");
        cliente.setCondicionIva(condicionIvaEnBlanco);
        assertEquals("IVA Responsable Inscripto", service.guardar(dto).getCondicionIva());
        cliente.setCondicionIva(null);
        assertEquals("IVA Responsable Inscripto", service.guardar(dto).getCondicionIva());
    }

    @Test
    void actualizarUsaCondicionIvaDelClienteEnLugarDeLaDelDto() {
        FacturaVentaRepository facturaRepository = mock(FacturaVentaRepository.class);
        ClienteService clienteService = mock(ClienteService.class);
        CondicionIvaRepository condicionIvaRepository = mock(CondicionIvaRepository.class);
        PuntoVentaRepository puntoVentaRepository = mock(PuntoVentaRepository.class);
        TipoMonedaRepository tipoMonedaRepository = mock(TipoMonedaRepository.class);
        ListaPrecioArticuloRepository listaPrecioArticuloRepository = mock(ListaPrecioArticuloRepository.class);
        UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);

        Cliente cliente = new Cliente();
        cliente.setDenominacion("Cliente solicitado");
        CondicionIva condicionIvaCliente = new CondicionIva();
        condicionIvaCliente.setDenominacion("IVA Exento");
        cliente.setCondicionIva(condicionIvaCliente);
        when(clienteService.buscarPorDenominacion("Cliente solicitado")).thenReturn(List.of(cliente));

        FacturaVenta factura = new FacturaVenta();
        factura.setEstado("BORRADOR");
        when(facturaRepository.findByNumero(123L)).thenReturn(Optional.of(factura));
        when(facturaRepository.save(any(FacturaVenta.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(usuarioRepository.findByUsuario("admin")).thenReturn(Optional.of(new Usuario()));

        when(condicionIvaRepository.findByDenominacionIgnoreCase("IVA Exento"))
                .thenReturn(Optional.of(condicionIvaCliente));
        when(puntoVentaRepository.findAll()).thenReturn(List.of(new PuntoVenta()));
        when(tipoMonedaRepository.findByCodigoAfip("ARS")).thenReturn(Optional.of(new TipoMoneda()));
        when(listaPrecioArticuloRepository.findAll()).thenReturn(List.of(new ListaPrecioArticulo()));

        FacturaVentaService service = new FacturaVentaService(
                facturaRepository, clienteService, condicionIvaRepository, puntoVentaRepository,
                tipoMonedaRepository, listaPrecioArticuloRepository, usuarioRepository, null);
        FacturaVentaDTO dto = new FacturaVentaDTO();
        dto.setClienteDenominacion("Cliente solicitado");
        dto.setCondicionIva("IVA Responsable Inscripto");

        FacturaVentaDTO resultado = service.actualizar(123L, dto).orElseThrow();

        assertEquals("IVA Exento", resultado.getCondicionIva());
    }

    @Test
    void actualizarRechazaFacturaEmitida() {
        FacturaVentaRepository repository = mock(FacturaVentaRepository.class);
        FacturaVenta factura = new FacturaVenta();
        factura.setEstado("EMITIDA");
        when(repository.findByNumero(123L)).thenReturn(Optional.of(factura));

        FacturaVentaService service = new FacturaVentaService(
                repository, null, null, null, null, null, null, null);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.actualizar(123L, new FacturaVentaDTO()));

        assertEquals("No se puede editar una factura ya emitida", exception.getMessage());
        verify(repository, never()).save(any(FacturaVenta.class));
    }

    @Test
    void eliminarBorraFacturaNoEmitida() {
        FacturaVentaRepository repository = mock(FacturaVentaRepository.class);
        FacturaVenta factura = new FacturaVenta();
        factura.setEstado("BORRADOR");
        when(repository.findByNumero(123L)).thenReturn(Optional.of(factura));

        FacturaVentaService service = new FacturaVentaService(
                repository, null, null, null, null, null, null, null);

        assertTrue(service.eliminar(123L));
        verify(repository).delete(factura);
    }

    @Test
    void eliminarDevuelveFalseSiNoExiste() {
        FacturaVentaRepository repository = mock(FacturaVentaRepository.class);
        when(repository.findByNumero(123L)).thenReturn(Optional.empty());

        FacturaVentaService service = new FacturaVentaService(
                repository, null, null, null, null, null, null, null);

        assertFalse(service.eliminar(123L));
        verify(repository, never()).delete(any(FacturaVenta.class));
    }

    @Test
    void eliminarRechazaFacturaEmitida() {
        FacturaVentaRepository repository = mock(FacturaVentaRepository.class);
        FacturaVenta factura = new FacturaVenta();
        factura.setEstado("EMITIDA");
        when(repository.findByNumero(123L)).thenReturn(Optional.of(factura));

        FacturaVentaService service = new FacturaVentaService(
                repository, null, null, null, null, null, null, null);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.eliminar(123L));

        assertEquals("No se puede eliminar una factura ya emitida", exception.getMessage());
        verify(repository, never()).delete(any(FacturaVenta.class));
    }

    @Test
    void emitirAutorizaFacturaConArcaYGuardaResultado() {
        FacturaVentaRepository repository = mock(FacturaVentaRepository.class);
        ArcaFacturacionService arcaService = mock(ArcaFacturacionService.class);
        FacturaVenta factura = new FacturaVenta();
        Date fechaEmision = new Date();
        PuntoVenta puntoVenta = new PuntoVenta();
        puntoVenta.setNumero(7);
        Cliente cliente = new Cliente();
        cliente.setCuitCuil("27-30111222-3");
        CondicionIva condicionIva = new CondicionIva();
        condicionIva.setCodigoAfip(1);
        condicionIva.setDenominacion("IVA Responsable Inscripto");
        factura.setPuntoVenta(puntoVenta);
        factura.setCliente(cliente);
        factura.setCondicionIva(condicionIva);
        factura.setFechaEmision(fechaEmision);
        factura.setImporteTotal(1234.5);
        when(repository.findByNumero(123L)).thenReturn(Optional.of(factura));
        when(arcaService.autorizarFactura(7, 1, 80, 27301112223L, fechaEmision, 1234.5, 1))
                .thenReturn(new ArcaFacturacionService.ResultadoEmisionArca(
                        "74123456789012", "20300115", "A", null));
        when(repository.save(factura)).thenReturn(factura);

        FacturaVentaService service = new FacturaVentaService(
                repository, null, null, null, null, null, null, arcaService);

        FacturaVentaDTO resultado = service.emitir(123L).orElseThrow();

        assertEquals("74123456789012", resultado.getCae());
        assertEquals("EMITIDA", resultado.getEstado());
        assertEquals("A", resultado.getResultadoAfip());
        assertEquals(Date.from(LocalDate.parse("20300115", DateTimeFormatter.BASIC_ISO_DATE)
                .atStartOfDay(ZoneId.systemDefault()).toInstant()), resultado.getCaeFechaVencimiento());
        verify(arcaService).autorizarFactura(7, 1, 80, 27301112223L, fechaEmision, 1234.5, 1);
        verify(repository).save(factura);
    }

    @Test
    void emitirUsaCondicionIvaConsumidorFinalPorDefectoCuandoNoHayCondicion() {
        FacturaVentaRepository repository = mock(FacturaVentaRepository.class);
        ArcaFacturacionService arcaService = mock(ArcaFacturacionService.class);
        FacturaVenta factura = new FacturaVenta();
        Date fechaEmision = new Date();
        factura.setFechaEmision(fechaEmision);
        factura.setImporteTotal(1234.5);
        when(repository.findByNumero(123L)).thenReturn(Optional.of(factura));
        when(arcaService.autorizarFactura(2, 11, 99, 0L, fechaEmision, 1234.5, 5))
                .thenReturn(new ArcaFacturacionService.ResultadoEmisionArca(
                        "74123456789012", "20300115", "A", null));
        when(repository.save(factura)).thenReturn(factura);

        FacturaVentaService service = new FacturaVentaService(
                repository, null, null, null, null, null, null, arcaService);

        service.emitir(123L).orElseThrow();

        verify(arcaService).autorizarFactura(2, 11, 99, 0L, fechaEmision, 1234.5, 5);
    }

    @Test
    void emitirUsaFacturaBParaConsumidorFinal() {
        FacturaVentaRepository repository = mock(FacturaVentaRepository.class);
        ArcaFacturacionService arcaService = mock(ArcaFacturacionService.class);
        FacturaVenta factura = new FacturaVenta();
        Date fechaEmision = new Date();
        CondicionIva condicionIva = new CondicionIva();
        condicionIva.setCodigoAfip(5);
        condicionIva.setDenominacion("Consumidor Final");
        factura.setCondicionIva(condicionIva);
        factura.setFechaEmision(fechaEmision);
        factura.setImporteTotal(1234.5);
        when(repository.findByNumero(123L)).thenReturn(Optional.of(factura));
        when(arcaService.autorizarFactura(2, 6, 99, 0L, fechaEmision, 1234.5, 5))
                .thenReturn(new ArcaFacturacionService.ResultadoEmisionArca(
                        "74123456789012", "20300115", "A", null));
        when(repository.save(factura)).thenReturn(factura);

        FacturaVentaService service = new FacturaVentaService(
                repository, null, null, null, null, null, null, arcaService);

        service.emitir(123L).orElseThrow();

        verify(arcaService).autorizarFactura(2, 6, 99, 0L, fechaEmision, 1234.5, 5);
    }

    @Test
    void emitirFacturaAUsaTipoCuitAunqueElDocumentoNoTengaOnceDigitos() {
        FacturaVentaRepository repository = mock(FacturaVentaRepository.class);
        ArcaFacturacionService arcaService = mock(ArcaFacturacionService.class);
        FacturaVenta factura = new FacturaVenta();
        Date fechaEmision = new Date();
        Cliente cliente = new Cliente();
        cliente.setCuitCuil("123-45");
        CondicionIva condicionIva = new CondicionIva();
        condicionIva.setCodigoAfip(1);
        condicionIva.setDenominacion("IVA Responsable Inscripto");
        factura.setCliente(cliente);
        factura.setCondicionIva(condicionIva);
        factura.setFechaEmision(fechaEmision);
        factura.setImporteTotal(1234.5);
        when(repository.findByNumero(123L)).thenReturn(Optional.of(factura));
        when(arcaService.autorizarFactura(2, 1, 80, 0L, fechaEmision, 1234.5, 1))
                .thenReturn(new ArcaFacturacionService.ResultadoEmisionArca(
                        "74123456789012", "20300115", "A", null));
        when(repository.save(factura)).thenReturn(factura);

        FacturaVentaService service = new FacturaVentaService(
                repository, null, null, null, null, null, null, arcaService);

        service.emitir(123L).orElseThrow();

        verify(arcaService).autorizarFactura(2, 1, 80, 0L, fechaEmision, 1234.5, 1);
    }
}