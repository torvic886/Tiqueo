package com.tiqueo.compartido.infra;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import tools.jackson.databind.json.JsonMapper;

/**
 * Acceso a la tabla {@code auditoria}. Se usa JDBC directo porque la tabla es de solo inserción
 * y el detalle es JSON libre (jsonb).
 */
@Repository
public class AuditoriaJdbc {

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    AuditoriaJdbc(JdbcClient jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    public void insertar(Long usuarioId, String accion, String entidad, Long entidadId, Map<String, ?> detalle) {
        String detalleJson = (detalle == null || detalle.isEmpty()) ? null : json.writeValueAsString(detalle);
        jdbc.sql("""
                INSERT INTO auditoria (ocurrido_en, usuario_id, accion, entidad, entidad_id, detalle)
                VALUES (:ocurrido, :usuario, :accion, :entidad, :entidadId, CAST(:detalle AS jsonb))
                """)
            .param("ocurrido", OffsetDateTime.now(clock))
            .param("usuario", usuarioId)
            .param("accion", accion)
            .param("entidad", entidad)
            .param("entidadId", entidadId)
            .param("detalle", detalleJson)
            .update();
    }
}
