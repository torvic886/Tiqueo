package com.tiqueo.configuracion.dominio;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Nombre de un respaldo: {@code tiqueo_AAAAMMDD_HHmm.dump}. Lleva {@code _2}, {@code _3}… si ya había uno en ese
 * minuto y {@code _previo} si se hizo justo antes de restaurar otro. Tiqueo solo lista, copia y borra archivos
 * que cumplen este formato, así que nunca toca otros archivos de la carpeta.
 */
public record ArchivoRespaldo(String nombre, LocalDateTime fecha, boolean previo) {

    private static final Pattern FORMATO = Pattern.compile("tiqueo_(\\d{8}_\\d{4})(?:_(\\d{1,3}))?(_previo)?\\.dump");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("uuuuMMdd_HHmm");

    public static ArchivoRespaldo nuevo(LocalDateTime fecha, int orden, boolean previo) {
        String nombre = "tiqueo_" + FECHA.format(fecha) + (orden > 1 ? "_" + orden : "") + (previo ? "_previo" : "")
            + ".dump";
        return new ArchivoRespaldo(nombre, fecha, previo);
    }

    /** Vacío si el nombre no es de un respaldo de Tiqueo. */
    public static Optional<ArchivoRespaldo> de(String nombre) {
        Matcher partes = FORMATO.matcher(nombre == null ? "" : nombre);
        if (!partes.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new ArchivoRespaldo(nombre, LocalDateTime.parse(partes.group(1), FECHA),
                partes.group(3) != null));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }
}
