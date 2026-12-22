package com.tiqueo.reportes.dominio;

/** Formato de salida. El tope del PDF evita documentos de cientos de páginas; para eso está Excel. */
public enum Formato {

    XLSX(200_000), PDF(5_000);

    private final int maximoFilas;

    Formato(int maximoFilas) {
        this.maximoFilas = maximoFilas;
    }

    public int maximoFilas() {
        return maximoFilas;
    }
}
