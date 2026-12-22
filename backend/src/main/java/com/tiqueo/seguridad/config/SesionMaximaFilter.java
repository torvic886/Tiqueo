package com.tiqueo.seguridad.config;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.tiqueo.compartido.Mantenimiento;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Cierra la sesión cuando supera la duración máxima (RF-SEG-06: 8 horas), aunque haya actividad.
 * También cierra las sesiones anteriores a la restauración de un respaldo: sus usuarios pueden ser otros.
 * El tiempo de inactividad del servidor también es de 8 horas; el bloqueo a los 15 minutos lo hace Angular.
 */
public final class SesionMaximaFilter extends OncePerRequestFilter {

    /** Atributo de sesión con el instante de inicio de sesión. */
    public static final String ATRIBUTO_INICIO = "tiqueo.sesion.inicio";

    private final Duration duracionMaxima;
    private final Clock clock;
    private final Mantenimiento mantenimiento;

    public SesionMaximaFilter(Duration duracionMaxima, Clock clock, Mantenimiento mantenimiento) {
        this.duracionMaxima = duracionMaxima;
        this.clock = clock;
        this.mantenimiento = mantenimiento;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        HttpSession sesion = peticion.getSession(false);
        if (sesion != null && (vencida(sesion) || !mantenimiento.sesionVigente(sesion.getCreationTime()))) {
            sesion.invalidate();
            SecurityContextHolder.clearContext();
        }
        cadena.doFilter(peticion, respuesta);
    }

    private boolean vencida(HttpSession sesion) {
        return sesion.getAttribute(ATRIBUTO_INICIO) instanceof Instant inicio
            && clock.instant().isAfter(inicio.plus(duracionMaxima));
    }
}
