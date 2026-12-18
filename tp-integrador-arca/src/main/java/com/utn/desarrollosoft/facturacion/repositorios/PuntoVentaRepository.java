package com.utn.desarrollosoft.facturacion.repositorios;

import com.utn.desarrollosoft.facturacion.entidades.PuntoVenta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PuntoVentaRepository extends JpaRepository<PuntoVenta, Long> {
    Optional<PuntoVenta> findByNumero(int numero);
}