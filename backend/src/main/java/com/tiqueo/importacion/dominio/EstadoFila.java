package com.tiqueo.importacion.dominio;

/** Clasificación de cada fila del archivo (RF-IMP-03). */
public enum EstadoFila {
    NUEVA, IGUAL, CON_CAMBIOS, DUPLICADA, INCOMPLETA, INVALIDA;

    /** Filas que no se pueden importar y se descargan para corregirlas (RF-IMP-05). */
    public boolean esError() {
        return this == DUPLICADA || this == INCOMPLETA || this == INVALIDA;
    }
}
