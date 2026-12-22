package com.tiqueo.compartido.infra;

import java.io.IOException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.tiqueo.compartido.Mantenimiento;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Rechaza la API durante el mantenimiento. Va antes que la seguridad, que también consulta la base de datos. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class MantenimientoFilter extends OncePerRequestFilter {

    private static final String CUERPO = """
        {"type":"about:blank","title":"Service Unavailable","status":503,"codigo":"MANTENIMIENTO",\
        "detail":"Tiqueo está restaurando un respaldo. Espere un momento e intente de nuevo."}""";

    private final Mantenimiento mantenimiento;

    MantenimientoFilter(Mantenimiento mantenimiento) {
        this.mantenimiento = mantenimiento;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest peticion) {
        return !peticion.getRequestURI().startsWith(peticion.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        if (!mantenimiento.entrar()) {
            respuesta.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
            respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            respuesta.setCharacterEncoding("UTF-8");
            respuesta.getWriter().write(CUERPO);
            return;
        }
        try {
            cadena.doFilter(peticion, respuesta);
        } finally {
            mantenimiento.salir();
        }
    }
}
