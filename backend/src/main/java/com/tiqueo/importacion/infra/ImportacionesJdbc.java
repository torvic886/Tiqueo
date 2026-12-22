package com.tiqueo.importacion.infra;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.tiqueo.importacion.ConsultaImportacion.Importacion;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Historial de importaciones: solo totales, nunca el contenido del archivo (03_MODELO_DATOS §3.11). */
@Repository
public class ImportacionesJdbc {

    private static final TypeReference<Map<String, String>> TITULOS = new TypeReference<>() { };

    private final JdbcClient jdbc;
    private final JsonMapper json;

    ImportacionesJdbc(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** Título de columna usado para cada campo en la última importación (RF-IMP-02). */
    public Map<String, String> ultimoMapeo() {
        return jdbc.sql("SELECT mapeo_columnas::text FROM importaciones ORDER BY id DESC LIMIT 1").query(String.class)
            .optional().map(texto -> json.readValue(texto, TITULOS)).orElse(Map.of());
    }

    public long insertar(String archivo, String hoja, Map<String, String> titulos, int total, int creados,
                         int actualizados, int omitidos, int conError, long usuarioId, Instant ahora) {
        return jdbc.sql("""
                INSERT INTO importaciones (archivo_nombre, hoja, mapeo_columnas, total_filas, creados, actualizados,
                                           omitidos, con_error, usuario_id, creado_en)
                VALUES (?, ?, CAST(? AS jsonb), ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
            .param(archivo).param(hoja).param(json.writeValueAsString(titulos)).param(total).param(creados)
            .param(actualizados).param(omitidos).param(conError).param(usuarioId).param(Timestamp.from(ahora))
            .query(Long.class).single();
    }

    public List<Importacion> listar(int limite, long desplazamiento) {
        return jdbc.sql("""
                SELECT i.*, u.nombre_completo AS usuario FROM importaciones i JOIN usuarios u ON u.id = i.usuario_id
                 ORDER BY i.id DESC LIMIT ? OFFSET ?""")
            .param(limite).param(desplazamiento)
            .query((f, n) -> new Importacion(f.getLong("id"), f.getString("archivo_nombre"), f.getString("hoja"),
                f.getInt("total_filas"), f.getInt("creados"), f.getInt("actualizados"), f.getInt("omitidos"),
                f.getInt("con_error"), f.getString("usuario"), f.getTimestamp("creado_en").toInstant()))
            .list();
    }

    public long contar() {
        return jdbc.sql("SELECT count(*) FROM importaciones").query(Long.class).single();
    }
}
