package com.tiqueo.sorteo.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.tiqueo.sorteo.ConsultaSorteo.BoletaRevisada;
import com.tiqueo.sorteo.ConsultaSorteo.EventoSorteo;
import com.tiqueo.sorteo.ConsultaSorteo.Ganador;
import com.tiqueo.sorteo.ConsultaSorteo.PremioSorteo;
import com.tiqueo.sorteo.dominio.Motivo;

/** Consultas del sorteo y registro de ganadores (03_MODELO_DATOS §3.10). */
@Repository
public class SorteoJdbc {

    private final JdbcClient jdbc;

    SorteoJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Conteo(long vigentes, long anuladas) {
    }

    /** Bloquea la boleta hasta el final de la transacción: no se puede anular mientras se registra como ganadora. */
    public void bloquearBoleta(long rifaId, long numero) {
        jdbc.sql("SELECT id FROM boletas WHERE rifa_id = ? AND numero = ? FOR UPDATE").param(rifaId).param(numero)
            .query(Long.class).optional();
    }

    public Optional<BoletaRevisada> boleta(long rifaId, long numero) {
        return jdbc.sql("""
                SELECT b.id, b.numero, b.rifa_id, r.nombre AS rifa, b.premio_id, p.nombre AS premio, b.cliente_id,
                       c.cedula, c.nombres || ' ' || c.apellidos AS cliente, c.telefono,
                       b.estado = 'ANULADA' AS anulada, b.copia_actual, b.creado_en,
                       EXISTS (SELECT 1 FROM ganadores g WHERE g.boleta_id = b.id) AS ganadora
                  FROM boletas b
                  JOIN rifas r    ON r.id = b.rifa_id
                  JOIN premios p  ON p.id = b.premio_id
                  JOIN clientes c ON c.id = b.cliente_id
                 WHERE b.rifa_id = ? AND b.numero = ?""")
            .param(rifaId).param(numero)
            .query((f, n) -> new BoletaRevisada(f.getLong("id"), f.getLong("numero"), f.getLong("rifa_id"),
                f.getString("rifa"), f.getLong("premio_id"), f.getString("premio"), f.getLong("cliente_id"),
                f.getString("cedula"), f.getString("cliente"), f.getString("telefono"), f.getBoolean("anulada"),
                f.getInt("copia_actual"), f.getTimestamp("creado_en").toInstant(), f.getBoolean("ganadora")))
            .optional();
    }

    /** Premios vigentes de la rifa con sus boletas vigentes y su ganador, en orden. */
    public List<PremioSorteo> premios(long rifaId) {
        return jdbc.sql("""
                SELECT p.id, p.orden, p.nombre,
                       (SELECT count(*) FROM boletas b WHERE b.rifa_id = p.rifa_id AND b.premio_id = p.id
                           AND b.estado = 'EMITIDA') AS boletas,
                       g.numero_copia, g.verificado_qr, g.creado_en, bg.numero, c.cedula,
                       c.nombres || ' ' || c.apellidos AS cliente, c.telefono, u.nombre_completo AS usuario
                  FROM premios p
                  LEFT JOIN ganadores g ON g.premio_id = p.id
                  LEFT JOIN boletas bg  ON bg.id = g.boleta_id
                  LEFT JOIN clientes c  ON c.id = g.cliente_id
                  LEFT JOIN usuarios u  ON u.id = g.usuario_id
                 WHERE p.rifa_id = ? AND p.retirado_en IS NULL
                 ORDER BY p.orden""")
            .param(rifaId)
            .query((f, n) -> new PremioSorteo(f.getLong("id"), f.getInt("orden"), f.getString("nombre"),
                f.getLong("boletas"), ganador(f)))
            .list();
    }

    public Conteo contarBoletas(long rifaId) {
        return jdbc.sql("""
                SELECT count(*) FILTER (WHERE estado = 'EMITIDA') AS vigentes,
                       count(*) FILTER (WHERE estado = 'ANULADA') AS anuladas FROM boletas WHERE rifa_id = ?""")
            .param(rifaId).query((f, n) -> new Conteo(f.getLong("vigentes"), f.getLong("anuladas"))).single();
    }

    public void insertarGanador(BoletaRevisada b, int copia, boolean conQr, long usuarioId, Instant ahora) {
        jdbc.sql("""
                INSERT INTO ganadores (rifa_id, premio_id, boleta_id, cliente_id, numero_copia, verificado_qr,
                                       usuario_id, creado_en) VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")
            .param(b.rifaId()).param(b.premioId()).param(b.id()).param(b.clienteId()).param(copia).param(conQr)
            .param(usuarioId).param(Timestamp.from(ahora)).update();
    }

    /** Boletas devueltas, rechazadas y ganadoras de la rifa, de la más reciente a la más antigua. */
    public List<EventoSorteo> eventos(long rifaId) {
        return jdbc.sql("""
                SELECT a.ocurrido_en, a.accion, CAST(a.detalle ->> 'numero' AS bigint) AS numero,
                       a.detalle ->> 'premio' AS premio, a.detalle ->> 'motivo' AS motivo,
                       coalesce(CAST(a.detalle ->> 'conQr' AS boolean), false) AS con_qr, u.nombre_completo AS usuario
                  FROM auditoria a LEFT JOIN usuarios u ON u.id = a.usuario_id
                 WHERE a.accion IN ('SORTEO_BOLETA_DEVUELTA', 'SORTEO_BOLETA_RECHAZADA', 'GANADOR_REGISTRADO')
                   AND a.entidad = 'RIFA' AND a.entidad_id = ?
                 ORDER BY a.id DESC""")
            .param(rifaId)
            .query((f, n) -> new EventoSorteo(f.getTimestamp("ocurrido_en").toInstant(), f.getString("accion"),
                f.getObject("numero", Long.class), f.getString("premio"), Motivo.etiquetaDe(f.getString("motivo")),
                f.getBoolean("con_qr"), f.getString("usuario")))
            .list();
    }

    private static Ganador ganador(ResultSet f) throws SQLException {
        Timestamp creado = f.getTimestamp("creado_en");
        return creado == null ? null : new Ganador(f.getLong("numero"), f.getString("cedula"), f.getString("cliente"),
            f.getString("telefono"), f.getInt("numero_copia"), f.getBoolean("verificado_qr"), f.getString("usuario"),
            creado.toInstant());
    }
}
