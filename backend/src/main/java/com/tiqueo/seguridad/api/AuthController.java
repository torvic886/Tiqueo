package com.tiqueo.seguridad.api;

import java.time.Clock;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.seguridad.AutenticacionService;
import com.tiqueo.seguridad.LimiteIntentosLogin;
import com.tiqueo.seguridad.UsuarioPrincipal;
import com.tiqueo.seguridad.api.AuthDtos.CambioPasswordSolicitud;
import com.tiqueo.seguridad.api.AuthDtos.ConfiguracionInicialSolicitud;
import com.tiqueo.seguridad.api.AuthDtos.DesbloqueoSolicitud;
import com.tiqueo.seguridad.api.AuthDtos.EstadoRespuesta;
import com.tiqueo.seguridad.api.AuthDtos.LoginSolicitud;
import com.tiqueo.seguridad.api.AuthDtos.UsuarioActualRespuesta;
import com.tiqueo.seguridad.config.SesionMaximaFilter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

/** Sesión de usuario: estado inicial, login, primer administrador, contraseña y desbloqueo (RF-SEG). */
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AutenticacionService autenticacion;
    private final SecurityContextRepository contextos;
    private final LimiteIntentosLogin limite;
    private final Clock clock;

    AuthController(AutenticacionService autenticacion, SecurityContextRepository contextos, LimiteIntentosLogin limite,
                   Clock clock) {
        this.limite = limite;
        this.autenticacion = autenticacion;
        this.contextos = contextos;
        this.clock = clock;
    }

    /** Indica si hay que crear el administrador inicial (05_FLUJOS F8). También entrega la cookie CSRF. */
    @GetMapping("/estado")
    EstadoRespuesta estado() {
        return new EstadoRespuesta(autenticacion.requiereConfiguracionInicial());
    }

    @PostMapping("/configuracion-inicial")
    @ResponseStatus(HttpStatus.CREATED)
    UsuarioActualRespuesta configuracionInicial(@Valid @RequestBody ConfiguracionInicialSolicitud solicitud,
                                                HttpServletRequest peticion, HttpServletResponse respuesta) {
        UsuarioPrincipal principal = autenticacion.configurarAdministradorInicial(solicitud.usuario(),
            solicitud.nombreCompleto(), solicitud.password());
        iniciarSesion(principal, peticion, respuesta);
        return UsuarioActualRespuesta.de(autenticacion.datosDe(principal.usuarioId()));
    }

    @PostMapping("/login")
    UsuarioActualRespuesta login(@Valid @RequestBody LoginSolicitud solicitud, HttpServletRequest peticion,
                                 HttpServletResponse respuesta) {
        String ip = peticion.getRemoteAddr();
        limite.verificar(ip);
        UsuarioPrincipal principal;
        try {
            principal = autenticacion.autenticar(solicitud.usuario(), solicitud.password());
        } catch (ErrorNegocio fallo) {
            limite.registrarFallo(ip);
            throw fallo;
        }
        iniciarSesion(principal, peticion, respuesta);
        return UsuarioActualRespuesta.de(autenticacion.datosDe(principal.usuarioId()));
    }

    @GetMapping("/yo")
    UsuarioActualRespuesta yo(@AuthenticationPrincipal UsuarioPrincipal principal) {
        return UsuarioActualRespuesta.de(autenticacion.datosDe(principal.usuarioId()));
    }

    @PostMapping("/cambiar-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cambiarPassword(@AuthenticationPrincipal UsuarioPrincipal principal,
                         @Valid @RequestBody CambioPasswordSolicitud solicitud, HttpServletRequest peticion) {
        conCierreSiSeBloquea(peticion, () ->
            autenticacion.cambiarPassword(principal.usuarioId(), solicitud.actual(), solicitud.nueva()));
    }

    /** Desbloqueo de la pantalla tras 15 minutos de inactividad (05_FLUJOS F8). */
    @PostMapping("/desbloquear")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void desbloquear(@AuthenticationPrincipal UsuarioPrincipal principal,
                     @Valid @RequestBody DesbloqueoSolicitud solicitud, HttpServletRequest peticion) {
        conCierreSiSeBloquea(peticion, () ->
            autenticacion.verificarParaDesbloquear(principal.usuarioId(), solicitud.password()));
    }

    /** Si el usuario queda bloqueado o inactivo, la sesión actual se cierra. */
    private static void conCierreSiSeBloquea(HttpServletRequest peticion, Runnable accion) {
        try {
            accion.run();
        } catch (ErrorNegocio error) {
            if ("USUARIO_BLOQUEADO".equals(error.codigo()) || "USUARIO_INACTIVO".equals(error.codigo())) {
                HttpSession sesion = peticion.getSession(false);
                if (sesion != null) {
                    sesion.invalidate();
                }
                SecurityContextHolder.clearContext();
            }
            throw error;
        }
    }

    /** Guarda la autenticación en una sesión nueva (evita la fijación de sesión). */
    private void iniciarSesion(UsuarioPrincipal principal, HttpServletRequest peticion,
                               HttpServletResponse respuesta) {
        HttpSession anterior = peticion.getSession(false);
        if (anterior != null) {
            anterior.invalidate();
        }
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(contexto);
        HttpSession sesion = peticion.getSession(true);
        sesion.setAttribute(SesionMaximaFilter.ATRIBUTO_INICIO, Instant.now(clock));
        contextos.saveContext(contexto, peticion, respuesta);
    }
}
