package com.tiqueo.importacion.dominio;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Encuentra la fila de títulos y propone qué columna corresponde a cada campo (RF-IMP-02). */
public final class Encabezado {

    /** Un archivo puede traer un título o un logo antes de los encabezados. */
    public static final int FILAS_BUSCADAS = 10;

    private Encabezado() {
    }

    /** Posición en la lista de la fila con más títulos reconocidos entre las primeras; la primera si ninguna. */
    public static int buscar(List<FilaExcel> filas) {
        int mejor = 0;
        int mejorPuntaje = 0;
        for (int i = 0; i < Math.min(FILAS_BUSCADAS, filas.size()); i++) {
            int puntaje = proponer(filas.get(i).celdas(), Map.of()).size();
            if (puntaje > mejorPuntaje) {
                mejor = i;
                mejorPuntaje = puntaje;
            }
        }
        return mejor;
    }

    /**
     * @param recordado título elegido para cada campo en la última importación; tiene prioridad si el archivo lo trae
     */
    public static Map<Campo, Integer> proponer(List<String> titulos, Map<String, String> recordado) {
        Map<Campo, Integer> mapeo = new EnumMap<>(Campo.class);
        Set<Integer> usadas = new HashSet<>();
        for (Campo campo : Campo.values()) {
            String titulo = Campo.normalizar(recordado.get(campo.clave()));
            asignar(mapeo, usadas, campo, titulos, t -> !titulo.isEmpty() && Campo.normalizar(t).equals(titulo));
        }
        for (int minimo = 2; minimo >= 1; minimo--) {
            int parecido = minimo;
            for (Campo campo : Campo.values()) {
                asignar(mapeo, usadas, campo, titulos, t -> campo.parecido(t) >= parecido);
            }
        }
        elegirNombre(mapeo, titulos);
        return mapeo;
    }

    /** El nombre viene en una columna o en dos, nunca de las dos formas. Un "Nombre" sin "Apellidos" es el completo. */
    private static void elegirNombre(Map<Campo, Integer> mapeo, List<String> titulos) {
        Integer completo = mapeo.get(Campo.NOMBRE_COMPLETO);
        boolean conApellidos = mapeo.containsKey(Campo.APELLIDOS);
        if (completo != null && conApellidos && !mapeo.containsKey(Campo.NOMBRES)
            && Campo.NOMBRES.parecido(titulos.get(completo)) == 2) {
            mapeo.put(Campo.NOMBRES, completo);
        }
        if (mapeo.containsKey(Campo.NOMBRES) && conApellidos) {
            mapeo.remove(Campo.NOMBRE_COMPLETO);
        } else if (completo != null) {
            mapeo.remove(Campo.NOMBRES);
            mapeo.remove(Campo.APELLIDOS);
        } else if (mapeo.containsKey(Campo.NOMBRES)) {
            mapeo.put(Campo.NOMBRE_COMPLETO, mapeo.remove(Campo.NOMBRES));
        }
    }

    private static void asignar(Map<Campo, Integer> mapeo, Set<Integer> usadas, Campo campo, List<String> titulos,
                                java.util.function.Predicate<String> coincide) {
        for (int i = 0; i < titulos.size() && !mapeo.containsKey(campo); i++) {
            if (!usadas.contains(i) && coincide.test(titulos.get(i))) {
                mapeo.put(campo, i);
                usadas.add(i);
            }
        }
    }
}
