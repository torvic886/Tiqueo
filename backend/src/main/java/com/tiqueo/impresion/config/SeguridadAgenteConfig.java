package com.tiqueo.impresion.config;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

import com.tiqueo.impresion.AgenteService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Seguridad de {@code /api/agente/**} (04_ARQUITECTURA §5): sin sesión ni cookies, solo el token de la estación.
 * Una sesión de usuario no sirve aquí, y el token no sirve en el resto de la API.
 */
@Configuration(proxyBeanMethods = false)
class SeguridadAgenteConfig {

    private static final String ROL = "AGENTE";
    private static final String SIN_TOKEN = """
        {"type":"about:blank","title":"Unauthorized","status":401,"codigo":"AGENTE_NO_AUTORIZADO",\
        "detail":"El token del agente de impresión no es válido."}""";

    @Bean
    @Order(0)
    SecurityFilterChain agente(HttpSecurity http, AgenteService agente) throws Exception {
        http
            .securityMatcher("/api/agente/**")
            .authorizeHttpRequests(peticiones -> peticiones.anyRequest().hasRole(ROL))
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .securityContext(contexto ->
                contexto.securityContextRepository(new RequestAttributeSecurityContextRepository()))
            .requestCache(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .addFilterBefore(new FiltroToken(agente), AuthorizationFilter.class)
            .exceptionHandling(errores -> errores
                .authenticationEntryPoint((peticion, respuesta, ex) -> {
                    respuesta.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                    respuesta.setCharacterEncoding("UTF-8");
                    respuesta.getWriter().write(SIN_TOKEN);
                }));
        return http.build();
    }

    private static final class FiltroToken extends OncePerRequestFilter {

        private static final String PORTADOR = "Bearer ";

        private final AgenteService agente;

        FiltroToken(AgenteService agente) {
            this.agente = agente;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta,
                                        FilterChain cadena) throws ServletException, IOException {
            String cabecera = peticion.getHeader(HttpHeaders.AUTHORIZATION);
            if (cabecera != null && cabecera.startsWith(PORTADOR)) {
                Optional<Long> estacion = agente.autenticar(cabecera.substring(PORTADOR.length()).strip());
                estacion.ifPresent(id -> {
                    SecurityContext contexto = SecurityContextHolder.createEmptyContext();
                    contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(id, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + ROL))));
                    SecurityContextHolder.setContext(contexto);
                });
            }
            cadena.doFilter(peticion, respuesta);
        }
    }
}
