package com.tiqueo.seguridad.api;

import com.tiqueo.seguridad.AutenticacionService.DatosUsuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Contratos JSON de {@code /api/auth} (04_ARQUITECTURA §4). */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record EstadoRespuesta(boolean requiereConfiguracionInicial) {
    }

    public record LoginSolicitud(
        @NotBlank(message = "Escriba el usuario.") String usuario,
        @NotBlank(message = "Escriba la contraseña.") String password) {
    }

    public record ConfiguracionInicialSolicitud(
        @NotBlank(message = "Escriba el usuario.")
        @Pattern(regexp = "^\\s*[A-Za-z0-9._-]{3,40}\\s*$",
                 message = "Use de 3 a 40 letras, números, punto, guion o guion bajo, sin espacios.")
        String usuario,
        @NotBlank(message = "Escriba el nombre.") @Size(max = 120, message = "Máximo 120 caracteres.")
        String nombreCompleto,
        @NotBlank(message = "Escriba la contraseña.") String password) {
    }

    public record CambioPasswordSolicitud(
        @NotBlank(message = "Escriba la contraseña actual.") String actual,
        @NotBlank(message = "Escriba la nueva contraseña.") String nueva) {
    }

    public record DesbloqueoSolicitud(@NotBlank(message = "Escriba la contraseña.") String password) {
    }

    public record UsuarioActualRespuesta(Long id, String usuario, String nombreCompleto, String rol,
                                         boolean debeCambiarPassword) {

        static UsuarioActualRespuesta de(DatosUsuario datos) {
            return new UsuarioActualRespuesta(datos.id(), datos.usuario(), datos.nombreCompleto(),
                datos.rol().name(), datos.debeCambiarPassword());
        }
    }
}
