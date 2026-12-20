package com.tiqueo.seguridad.infra;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.tiqueo.seguridad.dominio.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByUsuario(String usuario);
}
