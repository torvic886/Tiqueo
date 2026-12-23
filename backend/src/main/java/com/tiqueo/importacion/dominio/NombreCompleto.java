package com.tiqueo.importacion.dominio;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Separa un nombre escrito en una sola columna, con los nombres primero: "Juan Carlos Pérez Rojas".
 *
 * <p>Es una propuesta, no una certeza: con tres palabras no siempre se sabe si la segunda es nombre o apellido.
 * El nombre completo nunca cambia, solo dónde se divide.
 */
public record NombreCompleto(String nombres, String apellidos) {

    /** Van unidas a la palabra siguiente: "de la Cruz". */
    private static final Set<String> PARTICULAS = Set.of("de", "del", "la", "las", "los", "y", "san", "santa", "da",
        "di", "do", "dos", "van", "von");

    /** Segundos nombres frecuentes: con tres palabras, indican dos nombres y un apellido. */
    private static final Set<String> SEGUNDOS_NOMBRES = Set.of("adriana", "alberto", "alejandra", "alejandro",
        "alfonso", "alfredo", "amparo", "andrea", "andres", "angel", "angelica", "antonio", "armando", "arturo",
        "augusto", "beatriz", "camila", "camilo", "carlos", "carmen", "carolina", "catalina", "cecilia", "cesar",
        "cristina", "daniel", "daniela", "david", "diego", "dios", "eduardo", "elena", "emilio", "enrique",
        "esperanza", "esteban", "estela", "eugenia", "felipe", "fernanda", "fernando", "francisco", "gabriel",
        "gabriela", "guillermo", "helena", "hernando", "ignacio", "ines", "isabel", "ivan", "jairo", "javier",
        "jesus", "johana", "jorge", "jose", "juliana", "julian", "laura", "leonardo", "liliana", "lucia", "luis",
        "luisa", "manuel", "marcela", "margarita", "maria", "mario", "mateo", "mauricio", "mercedes", "miguel",
        "milena", "natalia", "nicolas", "pablo", "paola", "patricia", "paula", "pilar", "rafael", "ricardo",
        "roberto", "rocio", "rosa", "sebastian", "socorro", "sofia", "stella", "teresa", "valentina", "victoria",
        "viviana", "yaneth");

    /** Con una sola palabra, los apellidos quedan vacíos y la fila se marca como incompleta. */
    public static NombreCompleto separar(String texto) {
        List<String> partes = partes(texto);
        int nombres = switch (partes.size()) {
            case 0, 1 -> partes.size();
            case 2 -> 1;
            case 3 -> SEGUNDOS_NOMBRES.contains(ultimaPalabra(partes.get(1))) ? 2 : 1;
            default -> partes.size() - 2;
        };
        return new NombreCompleto(String.join(" ", partes.subList(0, nombres)),
            String.join(" ", partes.subList(nombres, partes.size())));
    }

    private static List<String> partes(String texto) {
        List<String> partes = new ArrayList<>();
        String pendiente = "";
        for (String palabra : (texto == null ? "" : texto).replaceAll("[\\s\\p{Z}]+", " ").strip().split(" ")) {
            String unida = pendiente + palabra;
            if (PARTICULAS.contains(Campo.normalizar(palabra))) {
                pendiente = unida + " ";
            } else {
                if (!unida.isEmpty()) {
                    partes.add(unida);
                }
                pendiente = "";
            }
        }
        if (!pendiente.isEmpty()) {
            partes.add(pendiente.strip());
        }
        return partes;
    }

    private static String ultimaPalabra(String parte) {
        return Campo.normalizar(parte.substring(parte.lastIndexOf(' ') + 1));
    }
}
