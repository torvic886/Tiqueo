package com.tiqueo.clientes.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.tiqueo.clientes.ConsultaClientes.Contadores;
import com.tiqueo.clientes.ConsultaClientes.Ficha;
import com.tiqueo.clientes.ConsultaClientes.Filtro;
import com.tiqueo.clientes.ConsultaClientes.Orden;
import com.tiqueo.clientes.ConsultaClientes.Resumen;

/**
 * Consultas de lectura de clientes en SQL (búsqueda por texto con pg_trgm y unaccent, V2).
 * Cada palabra buscada debe aparecer en la cédula, los nombres o los apellidos, sin importar tildes
 * ni mayúsculas.
 */
@Repository
public class ClientesConsultaJdbc {

    /** Misma expresión que el índice {@code ix_clientes_busqueda}: si cambia, el índice deja de usarse. */
    private static final String TEXTO = "tq_normalizar(c.cedula || ' ' || c.nombres || ' ' || c.apellidos)";

    private final JdbcClient jdbc;

    ClientesConsultaJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Resumen> buscar(List<String> palabras, Filtro filtro, Orden orden, int limite, long desplazamiento) {
        Condiciones condiciones = condiciones(palabras, filtro);
        String sql = """
            SELECT c.id, c.cedula, c.nombres, c.apellidos, c.telefono, c.activo, c.autoriza_datos_en
              FROM clientes c
            """ + condiciones.where() + " ORDER BY " + ordenSql(orden) + " LIMIT :limite OFFSET :desplazamiento";
        JdbcClient.StatementSpec consulta = jdbc.sql(sql)
            .param("limite", limite)
            .param("desplazamiento", desplazamiento);
        return condiciones.aplicar(consulta).query(ClientesConsultaJdbc::resumen).list();
    }

    public long contar(List<String> palabras, Filtro filtro) {
        Condiciones condiciones = condiciones(palabras, filtro);
        return condiciones.aplicar(jdbc.sql("SELECT count(*) FROM clientes c " + condiciones.where()))
            .query(Long.class).single();
    }

    public Contadores contadores() {
        return jdbc.sql("""
                SELECT count(*)                                         AS total,
                       count(*) FILTER (WHERE activo)                   AS activos,
                       count(*) FILTER (WHERE NOT activo)               AS inactivos,
                       count(*) FILTER (WHERE autoriza_datos_en IS NULL) AS sin_autorizacion
                  FROM clientes
                """)
            .query((rs, n) -> new Contadores(rs.getLong("total"), rs.getLong("activos"), rs.getLong("inactivos"),
                rs.getLong("sin_autorizacion")))
            .single();
    }

    public Optional<Ficha> ficha(Long id) {
        return jdbc.sql("""
                SELECT c.id, c.cedula, c.nombres, c.apellidos, c.telefono, c.activo, c.autoriza_datos_en,
                       c.creado_en, u.nombre_completo AS creado_por_nombre, c.importacion_id IS NOT NULL AS importado,
                       c.actualizado_en, c.version
                  FROM clientes c
                  JOIN usuarios u ON u.id = c.creado_por
                 WHERE c.id = :id
                """)
            .param("id", id)
            .query((rs, n) -> new Ficha(rs.getLong("id"), rs.getString("cedula"), rs.getString("nombres"),
                rs.getString("apellidos"), rs.getString("telefono"), rs.getBoolean("activo"),
                instante(rs, "autoriza_datos_en"), instante(rs, "creado_en"), rs.getString("creado_por_nombre"),
                rs.getBoolean("importado"), instante(rs, "actualizado_en"), rs.getInt("version")))
            .optional();
    }

    private static Condiciones condiciones(List<String> palabras, Filtro filtro) {
        List<String> partes = new ArrayList<>();
        List<String> patrones = new ArrayList<>();
        switch (filtro) {
            case ACTIVOS -> partes.add("c.activo");
            case INACTIVOS -> partes.add("NOT c.activo");
            case SIN_AUTORIZACION -> partes.add("c.autoriza_datos_en IS NULL");
            case TODOS -> { }
        }
        for (int i = 0; i < palabras.size(); i++) {
            // El patrón se normaliza igual que la columna: sin tildes y en minúsculas.
            partes.add(TEXTO + " LIKE tq_normalizar(:p" + i + ") ESCAPE '\\'");
            patrones.add("%" + escaparLike(palabras.get(i)) + "%");
        }
        String where = partes.isEmpty() ? "" : " WHERE " + String.join(" AND ", partes);
        return new Condiciones(where, patrones);
    }

    private record Condiciones(String where, List<String> patrones) {

        JdbcClient.StatementSpec aplicar(JdbcClient.StatementSpec consulta) {
            JdbcClient.StatementSpec resultado = consulta;
            for (int i = 0; i < patrones.size(); i++) {
                resultado = resultado.param("p" + i, patrones.get(i));
            }
            return resultado;
        }
    }

    private static String ordenSql(Orden orden) {
        return switch (orden) {
            case NOMBRE -> "c.apellidos, c.nombres, c.id";
            case CEDULA -> "length(c.cedula), c.cedula";
            case RECIENTES -> "c.creado_en DESC, c.id DESC";
        };
    }

    private static String escaparLike(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static Resumen resumen(ResultSet rs, int fila) throws SQLException {
        return new Resumen(rs.getLong("id"), rs.getString("cedula"), rs.getString("nombres"),
            rs.getString("apellidos"), rs.getString("telefono"), rs.getBoolean("activo"),
            instante(rs, "autoriza_datos_en"));
    }

    private static Instant instante(ResultSet rs, String columna) throws SQLException {
        OffsetDateTime valor = rs.getObject(columna, OffsetDateTime.class);
        return valor == null ? null : valor.toInstant();
    }
}
