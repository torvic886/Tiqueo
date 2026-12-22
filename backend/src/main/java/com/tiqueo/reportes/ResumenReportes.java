package com.tiqueo.reportes;

import java.time.LocalDate;
import java.util.List;

/** Indicadores y gráfico de la pantalla de Reportes. */
public record ResumenReportes(Indicadores indicadores, Agrupacion agrupacion, List<Punto> serie) {

    /** {@code entregadas} incluye las anuladas; {@code participantes} y {@code maximo} cuentan solo las vigentes. */
    public record Indicadores(long entregadas, long entregadasHoy, long participantes, long maximo, long anuladas,
                              long reimpresas) {
    }

    public enum Agrupacion { DIA, MES }

    /** Boletas entregadas en un día, o en el mes que empieza en {@code fecha}. */
    public record Punto(LocalDate fecha, long boletas) {
    }
}
