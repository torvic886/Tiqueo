package com.tiqueo.entregas.infra;

import java.time.LocalDate;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.tiqueo.entregas.ConsultaBoletas.BoletasRifa;
import com.tiqueo.entregas.ConsultaBoletas.Anulacion;
import com.tiqueo.entregas.ConsultaBoletas.Contadores;
import com.tiqueo.entregas.ConsultaBoletas.DetalleBoleta;
import com.tiqueo.entregas.ConsultaBoletas.EntregaHistorial;
import com.tiqueo.entregas.ConsultaBoletas.FilaHistorial;
import com.tiqueo.entregas.ConsultaBoletas.Filtros;
import com.tiqueo.entregas.ConsultaBoletas.FiltroEstado;

/** Consultas del historial y anulación de boletas (RF-HIS, 03_MODELO_DATOS §3.9). */
@Repository
public class HistorialJdbc {

    /** Alias comunes a las dos listas: {@code e} entrega y {@code c} cliente. */
    private static final String DESDE_BOLETAS = """
             FROM boletas b
             JOIN entregas e ON e.id = b.entrega_id
             JOIN clientes c ON c.id = b.cliente_id
            """;

    private final JdbcClient jdbc;

    HistorialJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<FilaHistorial> boletas(Filtros filtros, FiltroEstado estado, int limite, long desplazamiento) {
        Condiciones donde = condiciones(filtros, "b.numero = :numero");
        agregarEstado(donde, estado);
        return donde.aplicar(jdbc.sql("""
                SELECT b.id, b.numero, b.rifa_id, r.nombre AS rifa, p.nombre AS premio, b.cliente_id, c.cedula,
                       c.nombres || ' ' || c.apellidos AS cliente, u.nombre_completo AS usuario, b.creado_en,
                       b.copia_actual, b.estado
                """ + DESDE_BOLETAS + """
                 JOIN rifas r    ON r.id = b.rifa_id
                 JOIN premios p  ON p.id = b.premio_id
                 JOIN usuarios u ON u.id = e.usuario_id
                """ + donde.where() + " ORDER BY b.id DESC LIMIT :limite OFFSET :desplazamiento"))
            .param("limite", limite).param("desplazamiento", desplazamiento)
            .query((f, n) -> new FilaHistorial(f.getLong("id"), f.getLong("numero"), f.getLong("rifa_id"),
                f.getString("rifa"), f.getString("premio"), f.getLong("cliente_id"), f.getString("cedula"),
                f.getString("cliente"), f.getString("usuario"), f.getTimestamp("creado_en").toInstant(),
                f.getInt("copia_actual"), f.getString("estado"), null))
            .list();
    }

    public Contadores contarBoletas(Filtros filtros) {
        Condiciones donde = condiciones(filtros, "b.numero = :numero");
        return donde.aplicar(jdbc.sql("""
                SELECT count(*) AS total, count(*) FILTER (WHERE b.estado = 'EMITIDA') AS emitidas,
                       count(*) FILTER (WHERE b.estado = 'ANULADA') AS anuladas
                """ + DESDE_BOLETAS + donde.where()))
            .query((f, n) -> new Contadores(f.getLong("total"), f.getLong("emitidas"), f.getLong("anuladas")))
            .single();
    }

    /** Boletas del cliente agrupadas por rifa; las del sorteo más reciente, primero. */
    public List<BoletasRifa> porRifa(long clienteId, Long soloUsuario) {
        return jdbc.sql("""
                SELECT r.id, r.nombre, r.fecha_sorteo, count(*) FILTER (WHERE b.estado = 'EMITIDA') AS emitidas,
                       count(*) FILTER (WHERE b.estado = 'ANULADA') AS anuladas
                  FROM boletas b
                  JOIN entregas e ON e.id = b.entrega_id
                  JOIN rifas r    ON r.id = b.rifa_id
                 WHERE b.cliente_id = :cliente AND (CAST(:usuario AS bigint) IS NULL OR e.usuario_id = :usuario)
                 GROUP BY r.id ORDER BY r.fecha_sorteo DESC, r.id DESC""")
            .param("cliente", clienteId).param("usuario", soloUsuario)
            .query((f, n) -> new BoletasRifa(f.getLong("id"), f.getString("nombre"),
                f.getObject("fecha_sorteo", LocalDate.class), f.getLong("emitidas"), f.getLong("anuladas")))
            .list();
    }

    public List<EntregaHistorial> entregas(Filtros filtros, int limite, long desplazamiento) {
        Condiciones donde = condiciones(filtros, "(e.numero_desde <= :numero AND e.numero_hasta >= :numero)");
        return donde.aplicar(jdbc.sql("""
                SELECT e.id, r.nombre AS rifa, p.nombre AS premio, e.cliente_id, c.cedula,
                       c.nombres || ' ' || c.apellidos AS cliente, u.nombre_completo AS usuario, e.cantidad,
                       e.numero_desde, e.numero_hasta, e.creado_en,
                       (SELECT count(*) FROM boletas b WHERE b.entrega_id = e.id AND b.estado = 'ANULADA') AS anuladas
                  FROM entregas e
                  JOIN clientes c ON c.id = e.cliente_id
                  JOIN rifas r    ON r.id = e.rifa_id
                  JOIN premios p  ON p.id = e.premio_id
                  JOIN usuarios u ON u.id = e.usuario_id
                """ + donde.where() + " ORDER BY e.id DESC LIMIT :limite OFFSET :desplazamiento"))
            .param("limite", limite).param("desplazamiento", desplazamiento)
            .query((f, n) -> new EntregaHistorial(f.getLong("id"), f.getString("rifa"), f.getString("premio"),
                f.getLong("cliente_id"), f.getString("cedula"), f.getString("cliente"), f.getString("usuario"),
                f.getInt("cantidad"), f.getLong("numero_desde"), f.getLong("numero_hasta"),
                f.getTimestamp("creado_en").toInstant(), f.getInt("anuladas")))
            .list();
    }

    public long contarEntregas(Filtros filtros) {
        Condiciones donde = condiciones(filtros, "(e.numero_desde <= :numero AND e.numero_hasta >= :numero)");
        return donde.aplicar(jdbc.sql("SELECT count(*) FROM entregas e JOIN clientes c ON c.id = e.cliente_id "
                + donde.where()))
            .query(Long.class).single();
    }

    /** Detalle sin los trabajos de impresión. {@code soloUsuario} limita al operador a lo suyo. */
    public Optional<DetalleBoleta> detalle(long id, Long soloUsuario) {
        return jdbc.sql("""
                SELECT b.id, b.numero, b.estado, b.copia_actual, b.rifa_id, r.nombre AS rifa, p.nombre AS premio,
                       b.cliente_id, c.cedula, c.nombres || ' ' || c.apellidos AS cliente, e.id AS entrega_id,
                       e.cantidad, e.numero_desde, e.numero_hasta, u.nombre_completo AS usuario, b.creado_en,
                       a.motivo, ua.nombre_completo AS anulada_por, a.creado_en AS anulada_en,
                       EXISTS (SELECT 1 FROM ganadores g WHERE g.boleta_id = b.id) AS ganadora
                """ + DESDE_BOLETAS + """
                 JOIN rifas r    ON r.id = b.rifa_id
                 JOIN premios p  ON p.id = b.premio_id
                 JOIN usuarios u ON u.id = e.usuario_id
                 LEFT JOIN anulaciones a ON a.boleta_id = b.id
                 LEFT JOIN usuarios ua   ON ua.id = a.usuario_id
                WHERE b.id = :id AND (CAST(:usuario AS bigint) IS NULL OR e.usuario_id = :usuario)""")
            .param("id", id).param("usuario", soloUsuario)
            .query((f, n) -> new DetalleBoleta(f.getLong("id"), f.getLong("numero"), f.getString("estado"),
                f.getInt("copia_actual"), f.getLong("rifa_id"), f.getString("rifa"), f.getString("premio"),
                f.getLong("cliente_id"), f.getString("cedula"), f.getString("cliente"), f.getLong("entrega_id"),
                f.getInt("cantidad"), f.getLong("numero_desde"), f.getLong("numero_hasta"), f.getString("usuario"),
                f.getTimestamp("creado_en").toInstant(),
                f.getString("motivo") == null ? null : new Anulacion(f.getString("motivo"),
                    f.getString("anulada_por"), f.getTimestamp("anulada_en").toInstant()),
                f.getBoolean("ganadora"), List.of()))
            .optional();
    }

    /**
     * Bloquea la boleta y dice si ganó un premio. Son dos instrucciones a propósito: la segunda ve al ganador
     * que otra transacción acabe de confirmar mientras esta esperaba el bloqueo.
     */
    public boolean bloquearYVerSiGano(long boletaId) {
        jdbc.sql("SELECT id FROM boletas WHERE id = ? FOR UPDATE").param(boletaId).query(Long.class).single();
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM ganadores WHERE boleta_id = ?)").param(boletaId)
            .query(Boolean.class).single();
    }

    /** Pasa la boleta a ANULADA. {@code false} si ya lo estaba: dos anulaciones simultáneas no pasan ambas. */
    public boolean marcarAnulada(long boletaId) {
        return jdbc.sql("UPDATE boletas SET estado = 'ANULADA' WHERE id = ? AND estado = 'EMITIDA'")
            .param(boletaId).update() == 1;
    }

    /** Aumenta el número de copia y lo devuelve; vacío si la boleta está anulada. */
    public Optional<Integer> nuevaCopia(long boletaId) {
        return jdbc.sql("""
                UPDATE boletas SET copia_actual = copia_actual + 1 WHERE id = ? AND estado = 'EMITIDA'
                RETURNING copia_actual""")
            .param(boletaId).query(Integer.class).optional();
    }

    public boolean rifaTerminada(long rifaId) {
        return jdbc.sql("SELECT estado IN ('SORTEADA', 'CANCELADA') FROM rifas WHERE id = ?")
            .param(rifaId).query(Boolean.class).single();
    }

    public void insertarAnulacion(long boletaId, String motivo, long usuarioId) {
        jdbc.sql("INSERT INTO anulaciones (boleta_id, motivo, usuario_id) VALUES (?, ?, ?)")
            .param(boletaId).param(motivo).param(usuarioId).update();
    }

    private static void agregarEstado(Condiciones donde, FiltroEstado estado) {
        switch (estado) {
            case EMITIDAS -> donde.partes().add("b.estado = 'EMITIDA'");
            case ANULADAS -> donde.partes().add("b.estado = 'ANULADA'");
            case TODAS -> { }
        }
    }

    private static Condiciones condiciones(Filtros f, String condicionNumero) {
        Condiciones donde = new Condiciones(new ArrayList<>(), new LinkedHashMap<>());
        donde.agregar("e.rifa_id = :rifa", "rifa", f.rifaId());
        donde.agregar("e.premio_id = :premio", "premio", f.premioId());
        donde.agregar("e.cliente_id = :cliente", "cliente", f.clienteId());
        donde.agregar("e.usuario_id = :usuario", "usuario", f.usuarioId());
        if (f.desde() != null) {
            donde.agregar("e.creado_en >= :desde", "desde", Timestamp.from(EntregasJdbc.inicioDelDia(f.desde())));
        }
        if (f.hasta() != null) {
            donde.agregar("e.creado_en < :hasta", "hasta",
                Timestamp.from(EntregasJdbc.inicioDelDia(f.hasta().plusDays(1))));
        }
        if (f.numeroOCedula() != null) {
            donde.agregar("(" + condicionNumero + " OR c.cedula = :cedula)", "cedula", f.numeroOCedula());
            donde.parametros().put("numero", Long.valueOf(f.numeroOCedula()));
        }
        return donde;
    }

    /** Solo textos fijos del código llegan al SQL; los valores van siempre como parámetros. */
    private record Condiciones(List<String> partes, Map<String, Object> parametros) {

        void agregar(String condicion, String parametro, Object valor) {
            if (valor != null) {
                partes.add(condicion);
                parametros.put(parametro, valor);
            }
        }

        String where() {
            return partes.isEmpty() ? "" : " WHERE " + String.join(" AND ", partes);
        }

        JdbcClient.StatementSpec aplicar(JdbcClient.StatementSpec consulta) {
            return consulta.params(parametros);
        }
    }
}
