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

    /**
     * Error de validación de reglas de negocio con el mismo formato que la validación de Spring:
     * {@code codigo = VALIDACION} y {@code errores: [{campo, mensaje}]}, para mostrarlo junto al campo.
     */
    public static ErrorNegocio validacion(Map<String, String> erroresPorCampo) {
        java.util.List<Map<String, String>> errores = erroresPorCampo.entrySet().stream()
            .map(e -> Map.of("campo", e.getKey(), "mensaje", e.getValue()))
            .toList();
        return new ErrorNegocio(HttpStatus.BAD_REQUEST, "VALIDACION", "Revise los datos ingresados.",
            Map.of("errores", errores));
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
