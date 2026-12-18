package com.utn.desarrollosoft.facturacion.repositorios;

import com.utn.desarrollosoft.facturacion.entidades.Articulo;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecio;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecioArticulo;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public interface ListaPrecioArticuloRepository extends JpaRepository<ListaPrecioArticulo, Long>, JpaSpecificationExecutor<ListaPrecioArticulo> {
    List<ListaPrecioArticulo> findByArticulo_DenominacionContainingIgnoreCase(String denominacion);

    default Page<ListaPrecioArticulo> buscarProductos(Long listaPrecioId,
                                                       String listaPrecioNombre,
                                                       String q,
                                                       Pageable pageable) {
        Specification<ListaPrecioArticulo> specification = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            boolean filtrarPorListaPrecioId = listaPrecioId != null;
            boolean filtrarPorListaPrecioNombre = listaPrecioNombre != null && !listaPrecioNombre.isBlank();
            if (filtrarPorListaPrecioId || filtrarPorListaPrecioNombre) {
                Join<ListaPrecioArticulo, ListaPrecio> listaPrecio = root.join("listaPrecio", JoinType.INNER);
                if (filtrarPorListaPrecioId) {
                    predicates.add(criteriaBuilder.equal(listaPrecio.get("id"), listaPrecioId));
                }
                if (filtrarPorListaPrecioNombre) {
                    predicates.add(criteriaBuilder.equal(
                            criteriaBuilder.lower(listaPrecio.<String>get("denominacion")),
                            listaPrecioNombre.trim().toLowerCase(Locale.ROOT)));
                }
            }
            if (q != null && !q.isBlank()) {
                Join<ListaPrecioArticulo, Articulo> articulo = root.join("articulo", JoinType.INNER);
                String busqueda = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(articulo.<String>get("denominacion")), busqueda),
                        criteriaBuilder.like(criteriaBuilder.lower(articulo.<String>get("codigo")), busqueda)));
            }
            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(specification, pageable);
    }
}