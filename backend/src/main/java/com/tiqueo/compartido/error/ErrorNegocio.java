package com.tiqueo.compartido.error;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * Error esperado de una regla de negocio. Viaja al cliente como RFC 9457 con un {@code codigo}
 * estable (04_ARQUITECTURA §3.4) y un mensaje en español apto para mostrar al usuario.
 */
public class ErrorNegocio extends RuntimeException {

    private static final long serialVersionUID = 1L;
	private final HttpStatus estado;
    private final String codigo;
    private final Map<String, Object> datos;

    public ErrorNegocio(HttpStatus estado, String codigo, String mensaje) {
        this(estado, codigo, mensaje, Map.of());
    }

    public ErrorNegocio(HttpStatus estado, String codigo, String mensaje, Map<String, ?> datos) {
        super(mensaje);
        this.estado = estado;
        this.codigo = codigo;
        this.datos = Collections.unmodifiableMap(new LinkedHashMap<>(datos));
    }

    public HttpStatus estado() {
        return estado;
    }

    public String codigo() {
        return codigo;
    }

    /** Datos adicionales para el cliente (por ejemplo, minutos de bloqueo restantes). */
    public Map<String, Object> datos() {
        return datos;
    }
}
