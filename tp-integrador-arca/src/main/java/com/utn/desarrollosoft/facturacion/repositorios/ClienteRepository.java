package com.utn.desarrollosoft.facturacion.repositorios;

import com.utn.desarrollosoft.facturacion.entidades.Cliente;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {
    List<Cliente> findByDenominacionContainingIgnoreCase(String denominacion);
}