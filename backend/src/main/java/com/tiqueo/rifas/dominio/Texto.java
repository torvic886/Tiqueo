package com.tiqueo.rifas.dominio;

/** Normalización de textos escritos por el usuario. */
final class Texto {

    private Texto() {
    }

    /** Una sola línea: sin espacios sobrantes ni saltos de línea. */
    static String linea(String texto) {
        return texto == null ? null : texto.strip().replaceAll("\\s+", " ");
    }

    /** {@code null} si queda vacío; conserva los saltos de línea de un texto largo. */
    static String opcional(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.strip();
        return limpio.isEmpty() ? null : limpio;
    }
}
