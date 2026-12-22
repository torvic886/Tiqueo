package com.tiqueo.configuracion;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;

/** Lo que muestra Configuración → Respaldos. */
public final class ConsultaRespaldos {

    private ConsultaRespaldos() {
    }

    /** @param previo se hizo automáticamente antes de restaurar otro */
    public record Respaldo(String archivo, Instant creadoEn, long bytes, boolean previo) {
    }

    public record Falla(Instant momento, String mensaje) {
    }

    /**
     * @param automatico si en este equipo se hacen respaldos diarios
     * @param falla      último intento fallido, si después no hubo uno correcto
     */
    public record Estado(String carpeta, LocalTime hora, boolean automatico, Falla falla, List<Respaldo> respaldos) {
    }

    public record Copia(String archivo, String destino) {
    }

    /** @param previo respaldo de los datos que había antes de restaurar */
    public record Restauracion(String archivo, String previo) {
    }
}
