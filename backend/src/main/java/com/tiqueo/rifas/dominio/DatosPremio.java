package com.tiqueo.rifas.dominio;

import java.util.LinkedHashMap;
import java.util.Map;

/** Datos editables de un premio (RF-RIF-02), ya normalizados con {@link #normalizar()}. */
public record DatosPremio(String nombre, String descripcion) {

    public DatosPremio normalizar() {
        return new DatosPremio(Texto.linea(nombre), Texto.opcional(descripcion));
    }

    public Map<String, String> errores() {
        Map<String, String> errores = new LinkedHashMap<>();
        if (nombre == null || nombre.isEmpty()) {
            errores.put("nombre", "Escriba el nombre del premio.");
        } else if (nombre.length() > 120) {
            errores.put("nombre", "Máximo 120 caracteres.");
        }
        if (descripcion != null && descripcion.length() > 500) {
            errores.put("descripcion", "Máximo 500 caracteres.");
        }
        return errores;
    }
}
