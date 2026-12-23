package com.tiqueo.impresion.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.tiqueo.compartido.TiempoConfig;
import com.tiqueo.impresion.ColaImpresion.FilaTrabajo;
import com.tiqueo.impresion.ColaImpresion.FiltrosCola;
import com.tiqueo.impresion.ImpresionService.EstadoImpresion;
import com.tiqueo.impresion.ImpresionService.Trabajo;
import com.tiqueo.impresion.ImpresionService.UltimoTrabajo;

/** Tabla {@code trabajos_impresion} (03_MODELO_DATOS §3.7). */
@Repository
public class TrabajosJdbc {

    private final JdbcClient jdbc;

    TrabajosJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Un trabajo ORIGINAL pendiente por cada boleta de la entrega, en el orden de su número (RN-PRN-05). */
    public int encolarOriginales(long entregaId, long usuarioId) {
        return jdbc.sql("""
                INSERT INTO trabajos_impresion (boleta_id, tipo, numero_copia, estado, solicitado_por)
                SELECT id, 'ORIGINAL', 1, 'PENDIENTE', :usuario
                  FROM boletas WHERE entrega_id = :entrega ORDER BY numero""")
            .param("entrega", entregaId).param("usuario", usuarioId).update();
    }

    /** El trabajo más reciente de cada boleta. */
    public Map<Long, UltimoTrabajo> masReciente(Collection<Long> boletas) {
        Map<Long, UltimoTrabajo> ultimos = new HashMap<>();
        if (boletas.isEmpty()) {
            return ultimos;
        }
        jdbc.sql("""
                SELECT DISTINCT ON (boleta_id) boleta_id, id, estado, error_detalle
                  FROM trabajos_impresion WHERE boleta_id IN (:boletas)
                 ORDER BY boleta_id, id DESC""")
            .param("boletas", boletas)
            .query((f, n) -> ultimos.put(f.getLong("boleta_id"), new UltimoTrabajo(f.getLong("id"),
                EstadoImpresion.valueOf(f.getString("estado")), f.getString("error_detalle"))))
            .list();
        return ultimos;
    }

    public List<Trabajo> deBoleta(long boletaId) {
        return jdbc.sql("""
                SELECT t.id, t.tipo, t.numero_copia, t.motivo, t.estado, t.intentos, t.error_detalle,
                       u.nombre_completo AS solicitado_por, t.creado_en, t.finalizado_en
                  FROM trabajos_impresion t JOIN usuarios u ON u.id = t.solicitado_por
                 WHERE t.boleta_id = ? ORDER BY t.id""")
            .param(boletaId)
            .query((f, n) -> new Trabajo(f.getLong("id"), f.getString("tipo"), f.getInt("numero_copia"),
                f.getString("motivo"), EstadoImpresion.valueOf(f.getString("estado")), f.getInt("intentos"),
                f.getString("error_detalle"), f.getString("solicitado_por"), f.getTimestamp("creado_en").toInstant(),
                f.getTimestamp("finalizado_en") == null ? null : f.getTimestamp("finalizado_en").toInstant()))
            .list();
    }

    // ───────────── reimpresión, prueba y cancelación ─────────────

    public long encolarReimpresion(long boletaId, int copia, String motivo, long usuarioId) {
        return jdbc.sql("""
                INSERT INTO trabajos_impresion (boleta_id, tipo, numero_copia, motivo, solicitado_por)
                VALUES (?, 'REIMPRESION', ?, ?, ?) RETURNING id""")
            .param(boletaId).param(copia).param(motivo).param(usuarioId).query(Long.class).single();
    }

    public long encolarPrueba(long usuarioId) {
        return jdbc.sql("INSERT INTO trabajos_impresion (tipo, solicitado_por) VALUES ('PRUEBA', ?) RETURNING id")
            .param(usuarioId).query(Long.class).single();
    }

    /** La boleta tiene un trabajo que todavía puede salir por la impresora. */
    public boolean sinTerminar(long boletaId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM trabajos_impresion
                                WHERE boleta_id = ? AND estado IN ('PENDIENTE', 'EN_PROCESO'))""")
            .param(boletaId).query(Boolean.class).single();
    }

    /** @param boletaId {@code null} para toda la cola */
    public int cancelar(Long boletaId, boolean tambienEnProceso, String detalle, Instant ahora) {
        return jdbc.sql("""
                UPDATE trabajos_impresion
                   SET estado = 'CANCELADO', error_detalle = :detalle, finalizado_en = :ahora, vence_en = NULL
                 WHERE (CAST(:boleta AS bigint) IS NULL OR boleta_id = :boleta)
                   AND (estado = 'PENDIENTE' OR (estado = 'EN_PROCESO' AND (:enProceso OR vence_en < :ahora)))""")
            .param("boleta", boletaId, Types.BIGINT).param("detalle", detalle).param("ahora", utc(ahora))
            .param("enProceso", tambienEnProceso).update();
    }

    // ───────────── agente (03_MODELO_DATOS §4.2) ─────────────

    /**
     * Entrega trabajos al agente, en orden, y les da un plazo. Incluye los que otro intento dejó sin respuesta
     * (RN-PRN-02). Nunca una boleta anulada ni una copia que ya fue reemplazada.
     *
     * <p>{@code MATERIALIZED} es necesario: dentro de un {@code IN}, PostgreSQL puede repetir la subconsulta, y con
     * {@code SKIP LOCKED} cada repetición elige otras filas y se supera el máximo.
     */
    public List<Long> tomar(long estacionId, int maximo, Instant ahora, Instant vence) {
        return jdbc.sql("""
                WITH elegidos AS MATERIALIZED (
                    SELECT t.id FROM trabajos_impresion t
                     WHERE (t.estado = 'PENDIENTE' OR (t.estado = 'EN_PROCESO' AND t.vence_en < :ahora))
                       AND NOT EXISTS (SELECT 1 FROM boletas b WHERE b.id = t.boleta_id
                                          AND (b.estado = 'ANULADA' OR b.copia_actual <> t.numero_copia))
                     ORDER BY t.id LIMIT :maximo FOR UPDATE OF t SKIP LOCKED)
                UPDATE trabajos_impresion
                   SET estado = 'EN_PROCESO', estacion_id = :estacion, tomado_en = :ahora, vence_en = :vence,
                       intentos = intentos + 1, error_detalle = NULL, finalizado_en = NULL
                 WHERE id IN (SELECT id FROM elegidos)
                RETURNING id""")
            .param("estacion", estacionId).param("ahora", utc(ahora)).param("vence", utc(vence))
            .param("maximo", maximo).query(Long.class).list().stream().sorted().toList();
    }

    /** Datos de una boleta o prueba para imprimir. Los de la boleta son nulos en una prueba. */
    public record DatosImpresion(long trabajoId, String tipo, int copia, Long rifaId, String rifa, String premio,
                                 long numero, String cedula, String nombres, String apellidos, LocalDate fechaSorteo,
                                 Instant entregadaEn, String autorizacion, long claveFirmaId) {
    }

    public List<DatosImpresion> datos(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT t.id, t.tipo, t.numero_copia, v.*
                  FROM trabajos_impresion t LEFT JOIN vista_boleta_impresion v ON v.boleta_id = t.boleta_id
                 WHERE t.id IN (:ids) ORDER BY t.id""")
            .param("ids", ids)
            .query((f, n) -> new DatosImpresion(f.getLong("id"), f.getString("tipo"), f.getInt("numero_copia"),
                entero(f, "rifa_id"), f.getString("rifa"), f.getString("premio"), f.getLong("numero"),
                f.getString("cedula"), f.getString("nombres"), f.getString("apellidos"),
                f.getObject("fecha_sorteo", LocalDate.class), instante(f, "entregada_en"),
                f.getString("autorizacion"), f.getLong("clave_firma_id")))
            .list();
    }

    /**
     * Registra lo que informó el agente. Acepta el resultado de un trabajo cancelado mientras se imprimía: el papel
     * ya salió. Repetir el mismo informe no cambia nada.
     */
    public int finalizar(long id, long estacionId, boolean impreso, String error, Instant ahora) {
        return jdbc.sql("""
                UPDATE trabajos_impresion
                   SET estado = :estado, error_detalle = :error, finalizado_en = :ahora, vence_en = NULL
                 WHERE id = :id AND estacion_id = :estacion
                   AND (estado = 'EN_PROCESO' OR (estado = 'CANCELADO' AND :impreso))""")
            .param("estado", impreso ? "IMPRESO" : "FALLIDO").param("error", error, Types.VARCHAR)
            .param("ahora", utc(ahora)).param("id", id).param("estacion", estacionId).param("impreso", impreso)
            .update();
    }

    // ───────────── cola (RF-PRN-04, 06 y 07) ─────────────

    /** Condición para devolver un trabajo a la cola: es la copia vigente de una boleta emitida, o una prueba. */
    private static final String VIGENTE = """
        (t.boleta_id IS NULL OR EXISTS (SELECT 1 FROM boletas b WHERE b.id = t.boleta_id AND b.estado = 'EMITIDA'
                                           AND b.copia_actual = t.numero_copia))""";

    private static final String VISIBLE = """
        (CAST(:usuario AS bigint) IS NULL OR EXISTS (SELECT 1 FROM boletas b JOIN entregas e ON e.id = b.entrega_id
                                                      WHERE b.id = t.boleta_id AND e.usuario_id = :usuario))""";

    public Optional<FilaTrabajo> trabajo(long id, Long soloUsuario) {
        return jdbc.sql(SELECT_FILA + " WHERE t.id = :id AND " + VISIBLE)
            .param("id", id).param("usuario", soloUsuario, Types.BIGINT).query(TrabajosJdbc::fila).optional();
    }

    public boolean reintentar(long id) {
        return jdbc.sql("""
                UPDATE trabajos_impresion t
                   SET estado = 'PENDIENTE', error_detalle = NULL, finalizado_en = NULL
                 WHERE t.id = ? AND t.estado IN ('FALLIDO', 'CANCELADO') AND\s""" + VIGENTE)
            .param(id).update() == 1;
    }

    public boolean darPorImpreso(long id) {
        return jdbc.sql("UPDATE trabajos_impresion t SET estado = 'IMPRESO' WHERE t.id = ? AND t.estado = 'FALLIDO' AND "
            + VIGENTE).param(id).update() == 1;
    }

    public long enCola() {
        return jdbc.sql("SELECT count(*) FROM trabajos_impresion WHERE estado IN ('PENDIENTE', 'EN_PROCESO')")
            .query(Long.class).single();
    }

    /** Fallidas que todavía hay que resolver. */
    public long fallidas() {
        return jdbc.sql("SELECT count(*) FROM trabajos_impresion t WHERE t.estado = 'FALLIDO' AND t.boleta_id IS NOT NULL AND "
            + VIGENTE).query(Long.class).single();
    }

    private static final String DESDE_FILA = """
         FROM trabajos_impresion t
         JOIN usuarios u ON u.id = t.solicitado_por
         LEFT JOIN boletas bo  ON bo.id = t.boleta_id
         LEFT JOIN rifas r     ON r.id = bo.rifa_id
         LEFT JOIN clientes c  ON c.id = bo.cliente_id
        """;

    private static final String SELECT_FILA = """
        SELECT t.id, t.tipo, t.estado, t.numero_copia, t.motivo, t.intentos, t.error_detalle, t.boleta_id, bo.numero,
               r.nombre AS rifa, c.nombres || ' ' || c.apellidos AS cliente, u.nombre_completo AS solicitado_por,
               t.creado_en, t.finalizado_en, t.estado IN ('FALLIDO', 'CANCELADO') AND\s""" + VIGENTE
        + " AS reintentable " + DESDE_FILA;

    private static final String FILTRO = " WHERE " + VISIBLE + """
         AND (CAST(:rifa AS bigint) IS NULL OR bo.rifa_id = :rifa)
         AND (CAST(:estado AS varchar) IS NULL OR t.estado = :estado)
         AND (CAST(:tipo AS varchar) IS NULL OR t.tipo = :tipo)
         AND (CAST(:q AS varchar) IS NULL OR c.cedula = :q OR bo.numero = CAST(:q AS numeric))
         AND (CAST(:desde AS timestamptz) IS NULL OR t.creado_en >= :desde)
         AND (CAST(:hasta AS timestamptz) IS NULL OR t.creado_en < :hasta)
        """;

    public List<FilaTrabajo> buscar(FiltrosCola filtros, Long soloUsuario, int limite, long salto) {
        return filtrar(SELECT_FILA + FILTRO + " ORDER BY t.id DESC LIMIT :limite OFFSET :salto", filtros, soloUsuario)
            .param("limite", limite).param("salto", salto).query(TrabajosJdbc::fila).list();
    }

    public long contar(FiltrosCola filtros, Long soloUsuario) {
        return filtrar("SELECT count(*) " + DESDE_FILA + FILTRO, filtros, soloUsuario).query(Long.class).single();
    }

    private JdbcClient.StatementSpec filtrar(String sql, FiltrosCola f, Long soloUsuario) {
        return jdbc.sql(sql).param("usuario", soloUsuario, Types.BIGINT).param("rifa", f.rifaId(), Types.BIGINT)
            .param("estado", f.estado() == null ? null : f.estado().name(), Types.VARCHAR)
            .param("tipo", f.tipo(), Types.VARCHAR).param("q", f.numeroOCedula(), Types.VARCHAR)
            .param("desde", inicio(f.desde()), Types.TIMESTAMP_WITH_TIMEZONE)
            .param("hasta", f.hasta() == null ? null : inicio(f.hasta().plusDays(1)), Types.TIMESTAMP_WITH_TIMEZONE);
    }

    private static FilaTrabajo fila(ResultSet f, int n) throws SQLException {
        return new FilaTrabajo(f.getLong("id"), f.getString("tipo"), EstadoImpresion.valueOf(f.getString("estado")),
            f.getObject("numero_copia", Integer.class), f.getString("motivo"), f.getInt("intentos"),
            f.getString("error_detalle"), entero(f, "boleta_id"), entero(f, "numero"), f.getString("rifa"),
            f.getString("cliente"), f.getString("solicitado_por"), instante(f, "creado_en"),
            instante(f, "finalizado_en"), f.getBoolean("reintentable"));
    }

    private static Long entero(ResultSet f, String columna) throws SQLException {
        return f.getObject(columna, Long.class);
    }

    private static Instant instante(ResultSet f, String columna) throws SQLException {
        return f.getTimestamp(columna) == null ? null : f.getTimestamp(columna).toInstant();
    }

    private static OffsetDateTime inicio(LocalDate dia) {
        return dia == null ? null : dia.atStartOfDay(TiempoConfig.ZONA_COLOMBIA).toOffsetDateTime();
    }

    private static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }
}
