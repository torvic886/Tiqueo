package com.tiqueo.seguridad.api;

import com.tiqueo.seguridad.dominio.Rol;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Contratos JSON de {@code /api/usuarios}. */
public final class UsuariosDtos {

    private UsuariosDtos() {
    }

    public record NuevoUsuario(
        @NotBlank(message = "Escriba el usuario.")
        @Pattern(regexp = "^\\s*[A-Za-z0-9._-]{3,40}\\s*$",
                 message = "Use de 3 a 40 letras, números, punto, guion o guion bajo, sin espacios.")
        String usuario,
        @NotBlank(message = "Escriba el nombre.") @Size(max = 120, message = "Máximo 120 caracteres.")
        String nombreCompleto,
        @NotNull(message = "Elija el rol.") Rol rol,
        @NotBlank(message = "Escriba la contraseña temporal.") String passwordTemporal) {
    }

    public record EdicionUsuario(
        @NotBlank(message = "Escriba el nombre.") @Size(max = 120, message = "Máximo 120 caracteres.")
        String nombreCompleto,
        @NotNull(message = "Elija el rol.") Rol rol,
        boolean activo,
        @NotNull Integer version) {
    }

    public record PasswordTemporal(
        @NotBlank(message = "Escriba la contraseña temporal.") String passwordTemporal) {
    }
}
