package com.tiqueo.auditoria.infra;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.tiqueo.auditoria.ConsultaAuditoria.Evento;
import com.tiqueo.auditoria.ConsultaAuditoria.Filtros;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Consulta de solo lectura de {@code auditoria}, con el nombre legible de lo afectado. */
@Repository
public class ConsultaAuditoriaJdbc {

    private static final ZoneId COLOMBIA = ZoneId.of("America/Bogota");
    private static final TypeReference<Map<String, Object>> MAPA = new TypeReference<>() { };

    private final JdbcClient jdbc;
    private final JsonMapper json;

    ConsultaAuditoriaJdbc(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public List<Evento> buscar(Filtros filtros, int limite, long desplazamiento) {
        Map<String, Object> parametros = new LinkedHashMap<>();
        String where = where(filtros, parametros);
        return jdbc.sql("""
                SELECT a.id, a.ocurrido_en, u.nombre_completo AS usuario, a.accion, a.entidad, a.entidad_id,
                       CASE a.entidad
                         WHEN 'CLIENTE' THEN (SELECT nombres || ' ' || apellidos FROM clientes WHERE id = a.entidad_id)
                         WHEN 'RIFA'    THEN (SELECT nombre FROM rifas WHERE id = a.entidad_id)
                         WHEN 'PREMIO'  THEN (SELECT nombre FROM premios WHERE id = a.entidad_id)
                         WHEN 'USUARIO' THEN (SELECT nombre_completo FROM usuarios WHERE id = a.entidad_id)
                         WHEN 'BOLETA'  THEN (SELECT 'Boleta ' || lpad(numero::text, greatest(6, length(numero::text)), '0')
                                                FROM boletas WHERE id = a.entidad_id)
                         WHEN 'ENTREGA' THEN (SELECT c.nombres || ' ' || c.apellidos FROM entregas e
                                                JOIN clientes c ON c.id = e.cliente_id WHERE e.id = a.entidad_id)
                         WHEN 'IMPORTACION' THEN (SELECT archivo_nombre FROM importaciones WHERE id = a.entidad_id)
                       END AS referencia,
                       a.detalle::text AS detalle
                  FROM auditoria a LEFT JOIN usuarios u ON u.id = a.usuario_id
                """ + where + " ORDER BY a.id DESC LIMIT :limite OFFSET :desplazamiento")
            .params(parametros).param("limite", limite).param("desplazamiento", desplazamiento)
            .query((f, n) -> new Evento(f.getLong("id"), f.getTimestamp("ocurrido_en").toInstant(),
                f.getString("usuario"), f.getString("accion"), f.getString("entidad"),
                f.getObject("entidad_id", Long.class), f.getString("referencia"), leer(f.getString("detalle"))))
            .list();
    }

    public long contar(Filtros filtros) {
        Map<String, Object> parametros = new LinkedHashMap<>();
        String where = where(filtros, parametros);
        return jdbc.sql("SELECT count(*) FROM auditoria a " + where).params(parametros).query(Long.class).single();
    }

    private static String where(Filtros f, Map<String, Object> parametros) {
        List<String> partes = new ArrayList<>();
        if (f.entidad() != null && !f.entidad().isBlank()) {
            partes.add("a.entidad = :entidad");
            parametros.put("entidad", f.entidad());
        }
        if (f.usuarioId() != null) {
            partes.add("a.usuario_id = :usuario");
            parametros.put("usuario", f.usuarioId());
        }
        if (f.desde() != null) {
            partes.add("a.ocurrido_en >= :desde");
            parametros.put("desde", inicio(f.desde()));
        }
        if (f.hasta() != null) {
            partes.add("a.ocurrido_en < :hasta");
            parametros.put("hasta", inicio(f.hasta().plusDays(1)));
        }
        return partes.isEmpty() ? "" : " WHERE " + String.join(" AND ", partes);
    }

    private static Timestamp inicio(LocalDate dia) {
        return Timestamp.from(dia.atStartOfDay(COLOMBIA).toInstant());
    }

    private Map<String, Object> leer(String detalle) {
        return detalle == null ? Map.of() : json.readValue(detalle, MAPA);
    }
}
