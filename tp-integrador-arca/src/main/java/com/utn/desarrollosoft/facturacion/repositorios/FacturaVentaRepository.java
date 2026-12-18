package com.utn.desarrollosoft.facturacion.repositorios;

import com.utn.desarrollosoft.facturacion.entidades.Cliente;
import com.utn.desarrollosoft.facturacion.entidades.CondicionIva;
import com.utn.desarrollosoft.facturacion.entidades.FacturaVenta;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public interface FacturaVentaRepository extends JpaRepository<FacturaVenta, Long>, JpaSpecificationExecutor<FacturaVenta> {
    Optional<FacturaVenta> findByNumero(Long numero);

    default Page<FacturaVenta> buscarFiltradas(Long numeroFactura,
                                               String clienteDenominacion,
                                               String condicionIva,
                                               Date fechaDesde,
                                               Date fechaHasta,
                                               Pageable pageable) {
        Specification<FacturaVenta> specification = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (numeroFactura != null) {
                predicates.add(criteriaBuilder.equal(root.get("numero"), numeroFactura));
            }
            if (clienteDenominacion != null && !clienteDenominacion.isBlank()) {
                Join<FacturaVenta, Cliente> cliente = root.join("cliente", JoinType.LEFT);
                String denominacion = clienteDenominacion.trim().toLowerCase(Locale.ROOT);
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(cliente.<String>get("denominacion")),
                        "%" + denominacion + "%"));
            }
            if (condicionIva != null && !condicionIva.isBlank()) {
                Join<FacturaVenta, CondicionIva> condicion = root.join("condicionIva", JoinType.LEFT);
                String denominacion = condicionIva.trim().toLowerCase(Locale.ROOT);
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(condicion.<String>get("denominacion")),
                        "%" + denominacion + "%"));
            }
            if (fechaDesde != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.<Date>get("fechaEmision"), fechaDesde));
            }
            if (fechaHasta != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.<Date>get("fechaEmision"), fechaHasta));
            }
            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(specification, pageable);
    }
}