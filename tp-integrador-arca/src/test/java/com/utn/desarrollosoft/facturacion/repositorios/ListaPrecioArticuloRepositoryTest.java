package com.utn.desarrollosoft.facturacion.repositorios;

import com.utn.desarrollosoft.facturacion.entidades.Articulo;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecio;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecioArticulo;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class ListaPrecioArticuloRepositoryTest {

    @Test
    void buscarProductosAplicaFiltrosDinamicosYConservaLaPaginacion() {
        ListaPrecioArticuloRepository repository = mock(ListaPrecioArticuloRepository.class, CALLS_REAL_METHODS);
        Root<ListaPrecioArticulo> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class);
        PageRequest pageable = PageRequest.of(1, 8);
        whenListaPrecioYArticulo(root);
        configurarFindAll(repository, root, query, criteriaBuilder, pageable);

        Page<ListaPrecioArticulo> pagina = repository.buscarProductos(7L, " Minorista ", " CAFE ", pageable);

        assertEquals(0, pagina.getTotalElements());
        verify(criteriaBuilder).equal(isNull(), eq(7L));
        verify(criteriaBuilder).equal(isNull(), eq("minorista"));
        verify(criteriaBuilder, times(2)).like(isNull(), eq("%cafe%"));
        verify(criteriaBuilder).or(isNull(), isNull());
        verify(root).join("listaPrecio", JoinType.INNER);
        verify(root).join("articulo", JoinType.INNER);
        verify(repository).findAll(any(Specification.class), eq(pageable));
    }

    @Test
    void buscarProductosOmiteFiltrosNulosOVacios() {
        ListaPrecioArticuloRepository repository = mock(ListaPrecioArticuloRepository.class, CALLS_REAL_METHODS);
        Root<ListaPrecioArticulo> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class);
        PageRequest pageable = PageRequest.of(0, 8);
        configurarFindAll(repository, root, query, criteriaBuilder, pageable);

        repository.buscarProductos(null, "  ", "", pageable);

        verify(root, never()).join(any(String.class), any(JoinType.class));
        verify(repository).findAll(any(Specification.class), eq(pageable));
    }

    private void configurarFindAll(ListaPrecioArticuloRepository repository,
                                   Root<ListaPrecioArticulo> root,
                                   CriteriaQuery<?> query,
                                   CriteriaBuilder criteriaBuilder,
                                   PageRequest pageable) {
        doAnswer(invocation -> {
            Specification<ListaPrecioArticulo> specification = invocation.getArgument(0);
            specification.toPredicate(root, query, criteriaBuilder);
            return Page.empty(pageable);
        }).when(repository).findAll(any(Specification.class), eq(pageable));
    }

    @SuppressWarnings("unchecked")
    private void whenListaPrecioYArticulo(Root<ListaPrecioArticulo> root) {
        Join<ListaPrecioArticulo, ListaPrecio> listaPrecio = mock(Join.class);
        Join<ListaPrecioArticulo, Articulo> articulo = mock(Join.class);
        doReturn(listaPrecio).when(root).join("listaPrecio", JoinType.INNER);
        doReturn(articulo).when(root).join("articulo", JoinType.INNER);
    }
}