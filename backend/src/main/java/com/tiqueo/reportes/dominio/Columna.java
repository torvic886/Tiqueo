package com.tiqueo.reportes.dominio;

/** Columna de un reporte. {@code ancho} es el peso relativo en el PDF y, aproximadamente, los caracteres en Excel. */
public record Columna(String titulo, Tipo tipo, int ancho) {

    public enum Tipo { TEXTO, CANTIDAD, BOLETA, FECHA, FECHA_HORA }

    static Columna texto(String titulo, int ancho) {
        return new Columna(titulo, Tipo.TEXTO, ancho);
    }

    static Columna cantidad(String titulo) {
        return new Columna(titulo, Tipo.CANTIDAD, 12);
    }

    static Columna boleta() {
        return new Columna("Boleta", Tipo.BOLETA, 10);
    }

    static Columna fecha(String titulo) {
        return new Columna(titulo, Tipo.FECHA, 12);
    }

    static Columna fechaHora(String titulo) {
        return new Columna(titulo, Tipo.FECHA_HORA, 17);
    }
}
