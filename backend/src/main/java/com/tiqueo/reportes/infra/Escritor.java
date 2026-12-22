package com.tiqueo.reportes.infra;

/** Recibe las filas de una en una: el reporte nunca está completo en memoria antes de escribirse. */
public interface Escritor extends AutoCloseable {

    /** Valores en el orden de las columnas: String, Long, LocalDate, Instant o {@code null}. */
    void fila(Object[] valores);

    byte[] terminar();

    @Override
    void close();
}
