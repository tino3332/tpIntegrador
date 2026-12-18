package com.utn.desarrollosoft.facturacion.controladores;

import com.utn.desarrollosoft.facturacion.entidades.Articulo;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecio;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecioArticulo;
import com.utn.desarrollosoft.facturacion.repositorios.CondicionIvaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.ListaPrecioArticuloRepository;
import com.utn.desarrollosoft.facturacion.repositorios.PuntoVentaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.TipoMonedaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.UsuarioRepository;
import com.utn.desarrollosoft.facturacion.servicios.ClienteService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CatalogoControllerTest {

    @Test
    void obtenerProductosDevuelvePaginaFiltradaPorListaPrecioYBusqueda() {
        ListaPrecioArticuloRepository listaPrecioArticuloRepository = mock(ListaPrecioArticuloRepository.class);
        Articulo articulo = new Articulo();
        articulo.setCodigo("CAFE-1");
        articulo.setDenominacion("Cafe");
        ListaPrecio listaPrecio = new ListaPrecio();
        listaPrecio.setDenominacion("Minorista");
        ListaPrecioArticulo listaPrecioArticulo = new ListaPrecioArticulo();
        listaPrecioArticulo.setArticulo(articulo);
        listaPrecioArticulo.setListaPrecio(listaPrecio);
        listaPrecioArticulo.setPrecioVenta(1200.0);
        when(listaPrecioArticuloRepository.buscarProductos(3L, null, "cafe", PageRequest.of(0, 8)))
                .thenReturn(new PageImpl<>(List.of(listaPrecioArticulo), PageRequest.of(0, 8), 9));

        CatalogoController controller = crearController(listaPrecioArticuloRepository);

        ResponseEntity<Map<String, Object>> response = controller.obtenerProductos(0, 8, "3", " cafe ");

        assertEquals(1, ((List<?>) response.getBody().get("content")).size());
        assertEquals(9L, response.getBody().get("totalElements"));
        assertEquals(2, response.getBody().get("totalPages"));
        assertEquals(0, response.getBody().get("number"));
        verify(listaPrecioArticuloRepository).buscarProductos(3L, null, "cafe", PageRequest.of(0, 8));
    }

    @Test
    void obtenerCatalogosNoCargaTodosLosArticulos() {
        ListaPrecioArticuloRepository listaPrecioArticuloRepository = mock(ListaPrecioArticuloRepository.class);
        ClienteService clienteService = mock(ClienteService.class);
        when(clienteService.listarTodos()).thenReturn(List.of());

        CatalogoController controller = new CatalogoController(
                clienteService,
                mock(CondicionIvaRepository.class),
                mock(PuntoVentaRepository.class),
                mock(TipoMonedaRepository.class),
                listaPrecioArticuloRepository,
                mock(UsuarioRepository.class),
                mock(EntityManager.class));

        ResponseEntity<Map<String, Object>> response = controller.obtenerCatalogos();

        assertEquals(List.of(), response.getBody().get("articulos"));
        verify(listaPrecioArticuloRepository, never()).findAll();
    }

    private CatalogoController crearController(ListaPrecioArticuloRepository listaPrecioArticuloRepository) {
        return new CatalogoController(
                mock(ClienteService.class),
                mock(CondicionIvaRepository.class),
                mock(PuntoVentaRepository.class),
                mock(TipoMonedaRepository.class),
                listaPrecioArticuloRepository,
                mock(UsuarioRepository.class),
                mock(EntityManager.class));
    }
}