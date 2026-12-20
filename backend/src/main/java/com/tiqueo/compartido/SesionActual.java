package com.tiqueo.compartido;

import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Usuario en sesión para cualquier módulo, sin depender del módulo de seguridad. */
public final class SesionActual {

    private SesionActual() {
    }

    /** Identificador del usuario en sesión, si hay uno. */
    public static Optional<Long> usuarioId() {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion != null && autenticacion.getPrincipal() instanceof PrincipalTiqueo principal) {
            return Optional.of(principal.usuarioId());
        }
        return Optional.empty();
    }

    /** {@code true} si el usuario en sesión es administrador (D-15). */
    public static boolean esAdministrador() {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        return autenticacion != null
            && autenticacion.getAuthorities().stream().anyMatch(a -> "ROLE_ADM".equals(a.getAuthority()));
    }

    /** Identificador del usuario en sesión; falla si se llama sin sesión (error de programación). */
    public static Long usuarioIdObligatorio() {
        return usuarioId().orElseThrow(() -> new IllegalStateException("Operación sin usuario en sesión"));
    }
}
