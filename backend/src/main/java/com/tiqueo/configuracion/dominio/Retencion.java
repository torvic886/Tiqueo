package com.tiqueo.configuracion.dominio;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Qué respaldos se borran (D-31: 7 diarios y 4 semanales). Se conservan todos los de los 7 días más recientes que
 * tengan respaldo y el último de cada una de las 4 semanas más recientes. Se cuentan días con respaldo, no días del
 * calendario: tras unas vacaciones no se borra nada de lo anterior.
 */
public final class Retencion {

    private static final int DIAS = 7;
    private static final int SEMANAS = 4;

    private Retencion() {
    }

    public static List<ArchivoRespaldo> sobrantes(Collection<ArchivoRespaldo> respaldos) {
        List<ArchivoRespaldo> recientes = respaldos.stream()
            .sorted(Comparator.comparing(ArchivoRespaldo::fecha).thenComparing(ArchivoRespaldo::nombre).reversed())
            .toList();
        Set<LocalDate> dias = new HashSet<>();
        Set<String> semanas = new HashSet<>();
        List<ArchivoRespaldo> sobrantes = new ArrayList<>();
        for (ArchivoRespaldo respaldo : recientes) {
            LocalDate dia = respaldo.fecha().toLocalDate();
            boolean diario = dias.contains(dia) || dias.size() < DIAS && dias.add(dia);
            String semana = dia.get(IsoFields.WEEK_BASED_YEAR) + "-" + dia.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
            boolean semanal = semanas.size() < SEMANAS && semanas.add(semana);
            if (!diario && !semanal) {
                sobrantes.add(respaldo);
            }
        }
        return sobrantes;
    }
}
