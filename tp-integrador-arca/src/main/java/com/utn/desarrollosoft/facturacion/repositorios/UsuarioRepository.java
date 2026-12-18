package com.utn.desarrollosoft.facturacion.repositorios;

import com.utn.desarrollosoft.facturacion.entidades.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByUsuario(String usuario);
}