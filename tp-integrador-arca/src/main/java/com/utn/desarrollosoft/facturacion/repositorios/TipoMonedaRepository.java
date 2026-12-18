package com.utn.desarrollosoft.facturacion.repositorios;

import com.utn.desarrollosoft.facturacion.entidades.TipoMoneda;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TipoMonedaRepository extends JpaRepository<TipoMoneda, Long> {
    Optional<TipoMoneda> findByCodigoAfip(String codigoAfip);
}