package com.tiqueo.auditoria;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Tipos de lectura de la auditoría (RF-CFG-06). */
public final class ConsultaAuditoria {

    private ConsultaAuditoria() {
    }

    /** {@code null} significa "todos"; las fechas incluyen ambos días (hora de Colombia). */
    public record Filtros(String entidad, Long usuarioId, LocalDate desde, LocalDate hasta) {
    }

    /**
     * @param usuario    nombre de quien lo hizo; {@code null} si fue el sistema o un usuario desconocido
     * @param referencia nombre legible de lo afectado (cliente, rifa, número de boleta…)
     */
    public record Evento(long id, Instant ocurridoEn, String usuario, String accion, String entidad, Long entidadId,
                         String referencia, Map<String, Object> detalle) {
    }

    public record Pagina(List<Evento> elementos, long totalElementos, int pagina, int tamano) {
    }
}
