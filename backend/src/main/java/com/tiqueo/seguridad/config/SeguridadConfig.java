package com.tiqueo.seguridad.config;

import java.io.IOException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.Mantenimiento;
import com.tiqueo.compartido.PrincipalTiqueo;
import com.tiqueo.seguridad.AutenticacionService;

import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * Seguridad web (04_ARQUITECTURA §5): sesión con cookie HttpOnly y SameSite=Strict, CSRF con cookie
 * {@code XSRF-TOKEN} que Angular devuelve en la cabecera {@code X-XSRF-TOKEN}, respuestas de error en JSON
 * y duración máxima de la sesión. La cadena del agente de impresión está en {@code SeguridadAgenteConfig}.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SeguridadConfig {

    static final String COOKIE_SESION = "TIQUEO_SESION";

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    /**
     * Tiqueo autentica en {@code AutenticacionService}; este bean solo evita que Spring Boot cree un
     * usuario en memoria con contraseña generada.
     */
    @Bean
    UserDetailsService userDetailsService() {
        return usuario -> {
            throw new UsernameNotFoundException("Autenticación gestionada por AutenticacionService");
        };
    }

    @Bean
    @Order(1)
    SecurityFilterChain api(HttpSecurity http, SecurityContextRepository contextos, JsonMapper json,
                            SeguridadProperties propiedades, Clock clock, AuditoriaService auditoria,
                            AutenticacionService servicioAutenticacion, Mantenimiento mantenimiento)
            throws Exception {
        CookieCsrfTokenRepository csrf = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrf.setCookieCustomizer(cookie -> cookie.sameSite("Strict").path("/"));

        http
            .securityMatcher("/api/**")
            .authorizeHttpRequests(peticiones -> peticiones
                .requestMatchers(HttpMethod.GET, "/api/auth/estado", "/api/acceso/tiqueo.crt").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/configuracion-inicial").permitAll()
                .anyRequest().authenticated())
            .csrf(c -> c
                .spa()
                .csrfTokenRepository(csrf))
            .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
            .addFilterAfter(new SesionMaximaFilter(propiedades.sesionMaxima(), clock, mantenimiento),
                SecurityContextHolderFilter.class)
            .addFilterAfter(new UsuarioVigenteFilter(servicioAutenticacion, contextos, json), SesionMaximaFilter.class)
            .securityContext(contexto -> contexto.securityContextRepository(contextos))
            .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .requestCache(AbstractHttpConfigurer::disable)
            .logout(salida -> salida
                .logoutUrl("/api/auth/logout")
                .addLogoutHandler((peticion, respuesta, autenticacion) -> {
                    if (autenticacion != null && autenticacion.getPrincipal() instanceof PrincipalTiqueo p) {
                        auditoria.registrarComo(p.usuarioId(), "LOGOUT", "USUARIO", p.usuarioId(), Map.of());
                    }
                })
                .deleteCookies(COOKIE_SESION)
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
            .exceptionHandling(errores -> errores
                .authenticationEntryPoint((peticion, respuesta, ex) -> escribir(respuesta, json,
                    HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", "Inicie sesión para continuar."))
                .accessDeniedHandler((peticion, respuesta, ex) -> {
                    if (ex instanceof CsrfException) {
                        escribir(respuesta, json, HttpStatus.FORBIDDEN, "CSRF_INVALIDO",
                            "La página quedó desactualizada. Recárguela e intente de nuevo.");
                    } else {
                        escribir(respuesta, json, HttpStatus.FORBIDDEN, "SIN_PERMISO",
                            "No tiene permiso para realizar esta acción.");
                    }
                }))
            .headers(SeguridadConfig::cabeceras);
        return http.build();
    }

    /** Las pantallas de Angular son públicas (los datos no): solo necesitan las cabeceras de protección. */
    @Bean
    @Order(2)
    SecurityFilterChain paginas(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(peticiones -> peticiones.anyRequest().permitAll())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .headers(cabeceras -> {
                cabeceras(cabeceras);
                // Cada archivo decide cuánto se guarda en el navegador (PaginasWeb).
                cabeceras.cacheControl(HeadersConfigurer.CacheControlConfig::disable);
            });
        return http.build();
    }

    private static void cabeceras(HeadersConfigurer<HttpSecurity> cabeceras) {
        cabeceras
            .contentSecurityPolicy(csp -> csp.policyDirectives(
                "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                    + "img-src 'self' data: blob:; font-src 'self'; connect-src 'self'; "
                    + "frame-ancestors 'none'; base-uri 'self'; form-action 'self'"))
            .referrerPolicy(referer -> referer.policy(ReferrerPolicy.SAME_ORIGIN))
            // Con HSTS, un celular sin el certificado de Tiqueo no podría ni abrir la página para instalarlo.
            .httpStrictTransportSecurity(HeadersConfigurer.HstsConfig::disable);
    }

    /** Respuesta RFC 9457 para errores que ocurren antes de llegar a los controladores. */
    static void escribir(HttpServletResponse respuesta, JsonMapper json, HttpStatus estado, String codigo,
                         String mensaje) throws IOException {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("type", "about:blank");
        cuerpo.put("title", estado.getReasonPhrase());
        cuerpo.put("status", estado.value());
        cuerpo.put("detail", mensaje);
        cuerpo.put("codigo", codigo);
        respuesta.setStatus(estado.value());
        respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        respuesta.setCharacterEncoding("UTF-8");
        respuesta.getWriter().write(json.writeValueAsString(cuerpo));
    }
}
