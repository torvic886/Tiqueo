package com.tiqueo.rifas.dominio;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** Datos editables de una rifa (RF-RIF-01), ya normalizados con {@link #normalizar()}. */
public record DatosRifa(String nombre, String descripcion, LocalDate fechaSorteo, String autorizacion) {

    public DatosRifa normalizar() {
        return new DatosRifa(Texto.linea(nombre), Texto.opcional(descripcion), fechaSorteo,
            Texto.opcional(Texto.linea(autorizacion)));
    }

    /** Errores por campo; vacío si los datos son válidos. Espera datos normalizados. */
    public Map<String, String> errores() {
        Map<String, String> errores = new LinkedHashMap<>();
        if (nombre == null || nombre.isEmpty()) {
            errores.put("nombre", "Escriba el nombre de la rifa.");
        } else if (nombre.length() > 120) {
            errores.put("nombre", "Máximo 120 caracteres.");
        }
        if (descripcion != null && descripcion.length() > 1000) {
            errores.put("descripcion", "Máximo 1000 caracteres.");
        }
        if (fechaSorteo == null) {
            errores.put("fechaSorteo", "Elija la fecha del sorteo.");
        }
        if (autorizacion != null && autorizacion.length() > 120) {
            errores.put("autorizacion", "Máximo 120 caracteres.");
        }
        return errores;
    }
}
