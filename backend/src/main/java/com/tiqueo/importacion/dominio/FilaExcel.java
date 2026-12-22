package com.tiqueo.importacion.dominio;

import java.util.List;

/** Fila leída del archivo. {@code numero}: el que se ve en Excel. Las celdas vacías son "". */
public record FilaExcel(int numero, List<String> celdas) {

    public String celda(Integer columna) {
        return columna == null || columna >= celdas.size() ? "" : celdas.get(columna);
    }
}
