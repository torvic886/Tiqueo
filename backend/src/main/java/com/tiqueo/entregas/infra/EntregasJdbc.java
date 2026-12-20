package com.tiqueo.entregas.infra;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Entregas y boletas con SQL directo (03_MODELO_DATOS §4.1): la reserva del bloque de números es una sola
 * instrucción y las N boletas se insertan con una sola sentencia, aunque sean miles.
 */
@Repository
public class EntregasJdbc {

    private final JdbcClient jdbc;

    EntregasJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Reserva {@code cantidad} números: suma al contador de la rifa y devuelve el último del bloque. Bloquea la
     * fila de la rifa hasta el final de la transacción, así que dos entregas simultáneas reciben bloques
     * seguidos, sin duplicados ni huecos. Vacío si la rifa no está ACTIVA (RN-RIF-03).
     */
    public Optional<Long> reservarNumeros(long rifaId, int cantidad) {
        return jdbc.sql("""
                UPDATE rifas SET ultimo_numero = ultimo_numero + :cantidad, actualizado_en = now()
                 WHERE id = :rifa AND estado = 'ACTIVA'
                RETURNING ultimo_numero""")
            .param("cantidad", cantidad).param("rifa", rifaId)
            .query(Long.class).optional();
    }

    public long insertarEntrega(long rifaId, long premioId, long clienteId, long usuarioId, int cantidad,
                                long desde, long hasta) {
        return jdbc.sql("""
                INSERT INTO entregas (rifa_id, premio_id, cliente_id, usuario_id, cantidad, numero_desde, numero_hasta)
                VALUES (:rifa, :premio, :cliente, :usuario, :cantidad, :desde, :hasta)
                RETURNING id""")
            .param("rifa", rifaId).param("premio", premioId).param("cliente", clienteId).param("usuario", usuarioId)
            .param("cantidad", cantidad).param("desde", desde).param("hasta", hasta)
            .query(Long.class).single();
    }

    public int insertarBoletas(long entregaId, long rifaId, long premioId, long clienteId, long desde, long hasta,
                               long claveFirmaId) {
        return jdbc.sql("""
                INSERT INTO boletas (entrega_id, rifa_id, premio_id, cliente_id, numero, clave_firma_id)
                SELECT :entrega, :rifa, :premio, :cliente, numero, :clave
                  FROM generate_series(CAST(:desde AS bigint), CAST(:hasta AS bigint)) AS numero""")
            .param("entrega", entregaId).param("rifa", rifaId).param("premio", premioId).param("cliente", clienteId)
            .param("desde", desde).param("hasta", hasta).param("clave", claveFirmaId)
            .update();
    }

    /** Fila de una entrega con los nombres que muestra la pantalla. */
    public record FilaEntrega(long id, long rifaId, String rifa, long premioId, String premio, long clienteId,
                              String cedula, String nombres, String apellidos, long usuarioId, String usuario,
                              int cantidad, long desde, long hasta, Instant creadoEn) {
    }

    public record FilaBoleta(long id, long numero, String estado, int copia, long claveFirmaId) {
    }

    private static final String SELECT_ENTREGA = """
            SELECT e.id, e.rifa_id, r.nombre AS rifa, e.premio_id, p.nombre AS premio, e.cliente_id, c.cedula,
                   c.nombres, c.apellidos, e.usuario_id, u.nombre_completo AS usuario, e.cantidad, e.numero_desde,
                   e.numero_hasta, e.creado_en
              FROM entregas e
              JOIN rifas r    ON r.id = e.rifa_id
              JOIN premios p  ON p.id = e.premio_id
              JOIN clientes c ON c.id = e.cliente_id
              JOIN usuarios u ON u.id = e.usuario_id
            """;

    public Optional<FilaEntrega> entrega(long id) {
        return jdbc.sql(SELECT_ENTREGA + " WHERE e.id = ?").param(id).query(EntregasJdbc::filaEntrega).optional();
    }

    /** Entregas de una rifa desde el inicio del día indicado, las más recientes primero. */
    public List<FilaEntrega> delDia(long rifaId, Instant desde, Long soloUsuario, int limite) {
        String filtroUsuario = soloUsuario == null ? "" : " AND e.usuario_id = :usuario";
        var consulta = jdbc.sql(SELECT_ENTREGA + " WHERE e.rifa_id = :rifa AND e.creado_en >= :desde" + filtroUsuario
                + " ORDER BY e.id DESC LIMIT :limite")
            .param("rifa", rifaId).param("desde", java.sql.Timestamp.from(desde)).param("limite", limite);
        if (soloUsuario != null) {
            consulta = consulta.param("usuario", soloUsuario);
        }
        return consulta.query(EntregasJdbc::filaEntrega).list();
    }

    public List<FilaBoleta> boletas(long entregaId) {
        return jdbc.sql("""
                SELECT id, numero, estado, copia_actual, clave_firma_id FROM boletas
                 WHERE entrega_id = ? ORDER BY numero""")
            .param(entregaId)
            .query((fila, n) -> new FilaBoleta(fila.getLong("id"), fila.getLong("numero"), fila.getString("estado"),
                fila.getInt("copia_actual"), fila.getLong("clave_firma_id")))
            .list();
    }

    /** Boletas EMITIDAS del cliente en la rifa y en total (D-22, 03_MODELO_DATOS §4.4). */
    public long[] conteo(long clienteId, long rifaId) {
        return jdbc.sql("""
                SELECT count(*) FILTER (WHERE rifa_id = :rifa) AS en_rifa, count(*) AS total
                  FROM boletas WHERE cliente_id = :cliente AND estado = 'EMITIDA'""")
            .param("cliente", clienteId).param("rifa", rifaId)
            .query((fila, n) -> new long[] {fila.getLong("en_rifa"), fila.getLong("total")}).single();
    }

    /** Inicio del día en Colombia, para "las entregas de hoy". */
    public static Instant inicioDelDia(LocalDate dia) {
        return dia.atStartOfDay(java.time.ZoneId.of("America/Bogota")).toInstant();
    }

    private static FilaEntrega filaEntrega(java.sql.ResultSet fila, int n) throws java.sql.SQLException {
        return new FilaEntrega(fila.getLong("id"), fila.getLong("rifa_id"), fila.getString("rifa"),
            fila.getLong("premio_id"), fila.getString("premio"), fila.getLong("cliente_id"), fila.getString("cedula"),
            fila.getString("nombres"), fila.getString("apellidos"), fila.getLong("usuario_id"), fila.getString("usuario"),
            fila.getInt("cantidad"), fila.getLong("numero_desde"), fila.getLong("numero_hasta"),
            fila.getTimestamp("creado_en").toInstant());
    }
}
