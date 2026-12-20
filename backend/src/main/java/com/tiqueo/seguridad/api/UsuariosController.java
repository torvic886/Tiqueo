package com.tiqueo.seguridad.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.seguridad.UsuariosService;
import com.tiqueo.seguridad.UsuariosService.VistaUsuario;
import com.tiqueo.seguridad.api.UsuariosDtos.EdicionUsuario;
import com.tiqueo.seguridad.api.UsuariosDtos.NuevoUsuario;
import com.tiqueo.seguridad.api.UsuariosDtos.PasswordTemporal;

import jakarta.validation.Valid;

/** Gestión de usuarios (RF-SEG-03 y 04). Solo administradores. */
@RestController
@RequestMapping("/api/usuarios")
@PreAuthorize("hasRole('ADM')")
class UsuariosController {

    private final UsuariosService usuarios;

    UsuariosController(UsuariosService usuarios) {
        this.usuarios = usuarios;
    }

    @GetMapping
    List<VistaUsuario> listar() {
        return usuarios.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    VistaUsuario crear(@Valid @RequestBody NuevoUsuario solicitud) {
        return usuarios.crear(solicitud.usuario(), solicitud.nombreCompleto(), solicitud.rol(),
            solicitud.passwordTemporal());
    }

    @PutMapping("/{id}")
    VistaUsuario actualizar(@PathVariable Long id, @Valid @RequestBody EdicionUsuario solicitud) {
        return usuarios.actualizar(id, solicitud.nombreCompleto(), solicitud.rol(), solicitud.activo(),
            solicitud.version());
    }

    @PostMapping("/{id}/restablecer-password")
    VistaUsuario restablecerPassword(@PathVariable Long id, @Valid @RequestBody PasswordTemporal solicitud) {
        return usuarios.restablecerPassword(id, solicitud.passwordTemporal());
    }
}
