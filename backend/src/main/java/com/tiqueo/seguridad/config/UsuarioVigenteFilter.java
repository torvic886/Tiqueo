package com.tiqueo.seguridad.config;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

import com.tiqueo.seguridad.AutenticacionService;
import com.tiqueo.seguridad.AutenticacionService.DatosUsuario;
import com.tiqueo.seguridad.UsuarioPrincipal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import tools.jackson.databind.json.JsonMapper;

/**
 * La sesión guarda una copia del usuario. Si un administrador lo desactiva, la sesión se cierra en la
 * siguiente petición; si le cambia el rol o el nombre, la sesión se actualiza (RF-SEG-03).
 */
public final class UsuarioVigenteFilter extends OncePerRequestFilter {

    /** Lo único que puede hacer quien aún tiene contraseña temporal (D-41, decisión 8). */
    private static final Set<String> PERMITIDAS_CON_PASSWORD_TEMPORAL = Set.of("/api/auth/yo",
        "/api/auth/estado", "/api/auth/cambiar-password", "/api/auth/logout", "/api/auth/desbloquear");

    private final AutenticacionService autenticacion;
    private final SecurityContextRepository contextos;
    private final JsonMapper json;

    public UsuarioVigenteFilter(AutenticacionService autenticacion, SecurityContextRepository contextos,
                                JsonMapper json) {
        this.autenticacion = autenticacion;
        this.contextos = contextos;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        Authentication actual = SecurityContextHolder.getContext().getAuthentication();
        if (actual != null && actual.getPrincipal() instanceof UsuarioPrincipal principal) {
            Optional<DatosUsuario> datos = autenticacion.buscarDatos(principal.usuarioId());
            if (datos.isEmpty() || !datos.get().activo()) {
                HttpSession sesion = peticion.getSession(false);
                if (sesion != null) {
                    sesion.invalidate();
                }
                SecurityContextHolder.clearContext();
            } else {
                UsuarioPrincipal vigente = UsuarioPrincipal.de(datos.get());
                if (!vigente.equals(principal)) {
                    SecurityContext contexto = SecurityContextHolder.createEmptyContext();
                    contexto.setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(vigente, null, vigente.getAuthorities()));
                    SecurityContextHolder.setContext(contexto);
                    contextos.saveContext(contexto, peticion, respuesta);
                }
                String ruta = peticion.getRequestURI().substring(peticion.getContextPath().length());
                if (datos.get().debeCambiarPassword() && !PERMITIDAS_CON_PASSWORD_TEMPORAL.contains(ruta)) {
                    SeguridadConfig.escribir(respuesta, json, HttpStatus.FORBIDDEN, "CAMBIO_PASSWORD_OBLIGATORIO",
                        "Debe cambiar la contraseña temporal antes de continuar.");
                    return;
                }
            }
        }
        cadena.doFilter(peticion, respuesta);
    }
}
