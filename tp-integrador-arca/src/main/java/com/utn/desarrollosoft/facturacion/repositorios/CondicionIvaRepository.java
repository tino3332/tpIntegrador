package com.utn.desarrollosoft.facturacion.repositorios;

import com.utn.desarrollosoft.facturacion.entidades.CondicionIva;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CondicionIvaRepository extends JpaRepository<CondicionIva, Long> {
    Optional<CondicionIva> findByDenominacionIgnoreCase(String denominacion);
}