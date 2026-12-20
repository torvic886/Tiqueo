package com.tiqueo.soporte;

import org.springframework.test.web.servlet.request.RequestPostProcessor;

import jakarta.servlet.http.Cookie;

/**
 * Envía el token CSRF exactamente como Angular: cookie {@code XSRF-TOKEN} y cabecera {@code X-XSRF-TOKEN}
 * con el mismo valor (patrón "double submit" de {@code csrf.spa()}).
 *
 * <p>No se usa {@code SecurityMockMvcRequestPostProcessors.csrf()} porque reemplaza el repositorio CSRF del
 * filtro para todo el contexto y altera las pruebas que verifican la cookie real.
 */
public final class CsrfComoAngular {

    private static final String TOKEN = "token-csrf-de-prueba";

    private CsrfComoAngular() {
    }

    public static RequestPostProcessor csrf() {
        return peticion -> {
            Cookie[] previas = peticion.getCookies();
            Cookie[] cookies = previas == null ? new Cookie[1] : java.util.Arrays.copyOf(previas, previas.length + 1);
            cookies[cookies.length - 1] = new Cookie("XSRF-TOKEN", TOKEN);
            peticion.setCookies(cookies);
            peticion.addHeader("X-XSRF-TOKEN", TOKEN);
            return peticion;
        };
    }
}
