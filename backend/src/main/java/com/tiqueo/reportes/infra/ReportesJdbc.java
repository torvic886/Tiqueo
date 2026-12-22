package com.tiqueo.reportes.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.tiqueo.compartido.TiempoConfig;
import com.tiqueo.reportes.ResumenReportes.Indicadores;
import com.tiqueo.reportes.ResumenReportes.Punto;
import com.tiqueo.reportes.dominio.Columna;
import com.tiqueo.reportes.dominio.Filtros;
import com.tiqueo.reportes.dominio.TipoReporte;

/** Consultas de solo lectura de los reportes (04_ARQUITECTURA §3.1). */
@Repository
public class ReportesJdbc {

    private static final int LECTURA = 1_000;

    /** Alias comunes: {@code b} boleta, {@code e} entrega, {@code c} cliente, {@code r} rifa, {@code p} premio. */
    private static final String BOLETAS = """
             FROM boletas b
             JOIN entregas e ON e.id = b.entrega_id
             JOIN clientes c ON c.id = b.cliente_id
             JOIN rifas r    ON r.id = b.rifa_id
             JOIN premios p  ON p.id = b.premio_id
             JOIN usuarios u ON u.id = e.usuario_id
            """;
    private static final String PARTICIPANTE = "c.nombres || ' ' || c.apellidos";
    private static final String ESTADO = "CASE b.estado WHEN 'ANULADA' THEN 'Anulada' ELSE 'Vigente' END";
    private static final String DIA = "(e.creado_en AT TIME ZONE 'America/Bogota')::date";
    private static final String VIGENTES = "count(*) FILTER (WHERE b.estado = 'EMITIDA')";
    private static final String ANULADAS = "count(*) FILTER (WHERE b.estado = 'ANULADA')";

    /** Consulta de un reporte: {@code fecha} es la columna a la que se aplica el filtro de fechas. */
    private record Consulta(String seleccion, String desde, String fecha, String orden) {
    }

    private final JdbcClient jdbc;

    ReportesJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Entrega las filas de una en una. Necesita una transacción: PostgreSQL solo así lee por bloques. */
    public void recorrer(TipoReporte tipo, Filtros filtros, int maximo, Consumer<Object[]> destino) {
        Consulta c = consulta(tipo);
        Map<String, Object> parametros = new LinkedHashMap<>();
        String donde = condiciones(tipo == TipoReporte.IMPORTACIONES ? soloFechas(filtros) : filtros, c.fecha(),
            parametros);
        List<Columna> columnas = tipo.columnas();
        jdbc.sql(c.seleccion() + c.desde() + donde + c.orden() + " LIMIT :maximo")
            .params(parametros).param("maximo", maximo).withFetchSize(LECTURA)
            .query(fila -> {
                Object[] valores = new Object[columnas.size()];
                for (int i = 0; i < valores.length; i++) {
                    valores[i] = valor(fila, i + 1, columnas.get(i).tipo());
                }
                destino.accept(valores);
            });
    }

    public Indicadores indicadores(Filtros filtros, Instant inicioDeHoy) {
        Map<String, Object> parametros = new LinkedHashMap<>();
        String donde = condiciones(filtros, "e.creado_en", parametros);
        return jdbc.sql("""
                WITH por_cliente AS (
                    SELECT b.cliente_id, count(*) AS entregadas,
                           count(*) FILTER (WHERE e.creado_en >= :hoy) AS hoy,
                           count(*) FILTER (WHERE b.estado = 'EMITIDA') AS vigentes,
                           count(*) FILTER (WHERE b.copia_actual > 1) AS reimpresas
                """ + BOLETAS + donde + """
                     GROUP BY b.cliente_id)
                SELECT coalesce(sum(entregadas), 0) AS entregadas, coalesce(sum(hoy), 0) AS hoy,
                       count(*) FILTER (WHERE vigentes > 0) AS participantes, coalesce(max(vigentes), 0) AS maximo,
                       coalesce(sum(entregadas - vigentes), 0) AS anuladas, coalesce(sum(reimpresas), 0) AS reimpresas
                  FROM por_cliente""")
            .params(parametros).param("hoy", Timestamp.from(inicioDeHoy))
            .query((f, n) -> new Indicadores(f.getLong("entregadas"), f.getLong("hoy"), f.getLong("participantes"),
                f.getLong("maximo"), f.getLong("anuladas"), f.getLong("reimpresas")))
            .single();
    }

    /** Solo los días con entregas, en orden. */
    public List<Punto> porDia(Filtros filtros) {
        Map<String, Object> parametros = new LinkedHashMap<>();
        String donde = condiciones(filtros, "e.creado_en", parametros);
        return jdbc.sql("SELECT " + DIA + " AS dia, count(*) AS boletas" + BOLETAS + donde + " GROUP BY 1 ORDER BY 1")
            .params(parametros)
            .query((f, n) -> new Punto(f.getObject("dia", LocalDate.class), f.getLong("boletas"))).list();
    }

    /** Nombres para describir los filtros en el encabezado del reporte. */
    public String nombre(String tabla, long id) {
        String sql = switch (tabla) {
            case "rifa" -> "SELECT nombre || ' (sorteo ' || to_char(fecha_sorteo, 'DD/MM/YYYY') || ')' FROM rifas WHERE id = ?";
            case "premio" -> "SELECT nombre FROM premios WHERE id = ?";
            case "usuario" -> "SELECT nombre_completo FROM usuarios WHERE id = ?";
            default -> throw new IllegalArgumentException(tabla);
        };
        return jdbc.sql(sql).param(id).query(String.class).optional().orElse("no existe");
    }

    private static Consulta consulta(TipoReporte tipo) {
        return switch (tipo) {
            case BOLETAS -> new Consulta("SELECT r.nombre, p.nombre, b.numero, c.cedula, " + PARTICIPANTE
                + ", b.creado_en, u.nombre_completo, " + ESTADO, BOLETAS, "e.creado_en",
                " ORDER BY b.rifa_id, b.numero");
            case CLIENTES -> new Consulta("SELECT c.cedula, " + PARTICIPANTE
                + ", r.nombre, p.nombre, b.numero, b.creado_en, u.nombre_completo, " + ESTADO, BOLETAS, "e.creado_en",
                " ORDER BY c.apellidos, c.nombres, c.id, b.rifa_id, b.numero");
            case CANTIDADES -> new Consulta("SELECT " + DIA + ", r.nombre, p.nombre, u.nombre_completo, "
                + "count(DISTINCT e.id), count(*), " + ANULADAS + ", " + VIGENTES, BOLETAS, "e.creado_en",
                " GROUP BY 1, r.id, p.id, u.id ORDER BY 1 DESC, r.id, p.orden, u.nombre_completo, u.id");
            case PARTICIPANTES -> new Consulta("SELECT rank() OVER (ORDER BY " + VIGENTES + " DESC), c.cedula, "
                + PARTICIPANTE + ", count(DISTINCT e.id), " + VIGENTES + ", " + ANULADAS, BOLETAS, "e.creado_en",
                " GROUP BY c.id ORDER BY 1, c.apellidos, c.nombres, c.id");
            case ANULADAS -> new Consulta("SELECT r.nombre, p.nombre, b.numero, c.cedula, " + PARTICIPANTE
                + ", a.creado_en, ua.nombre_completo, a.motivo",
                BOLETAS + " JOIN anulaciones a ON a.boleta_id = b.id JOIN usuarios ua ON ua.id = a.usuario_id ",
                "a.creado_en", " ORDER BY a.id DESC");
            case IMPRESION -> new Consulta("SELECT r.nombre, b.numero, " + PARTICIPANTE + """
                , CASE t.tipo WHEN 'ORIGINAL' THEN 'Original' ELSE 'Reimpresión' END, t.numero_copia, t.creado_en,
                us.nombre_completo, CASE t.estado WHEN 'PENDIENTE' THEN 'En cola' WHEN 'EN_PROCESO' THEN 'Imprimiendo'
                WHEN 'IMPRESO' THEN 'Impresa' WHEN 'CANCELADO' THEN 'Cancelada' ELSE 'Falló' END, t.finalizado_en,
                nullif(concat_ws(' · ', t.motivo, t.error_detalle), '')""",
                BOLETAS + " JOIN trabajos_impresion t ON t.boleta_id = b.id JOIN usuarios us ON us.id = t.solicitado_por ",
                "t.creado_en", " ORDER BY t.id DESC");
            case GANADORES -> new Consulta("SELECT r.nombre, p.nombre, b.numero, c.cedula, " + PARTICIPANTE
                + ", CASE WHEN g.verificado_qr THEN 'Firma del QR' ELSE 'Número digitado' END, g.creado_en, "
                + "ug.nombre_completo",
                BOLETAS + " JOIN ganadores g ON g.boleta_id = b.id JOIN usuarios ug ON ug.id = g.usuario_id ",
                "g.creado_en", " ORDER BY r.fecha_sorteo DESC, r.id, p.orden");
            case IMPORTACIONES -> new Consulta("SELECT i.creado_en, i.archivo_nombre, u.nombre_completo, i.total_filas, "
                + "i.creados, i.actualizados, i.omitidos, i.con_error",
                " FROM importaciones i JOIN usuarios u ON u.id = i.usuario_id ", "i.creado_en", " ORDER BY i.id DESC");
        };
    }

    private static Filtros soloFechas(Filtros f) {
        return new Filtros(null, null, null, null, f.desde(), f.hasta());
    }

    /** Solo textos fijos del código llegan al SQL; los valores van siempre como parámetros. */
    private static String condiciones(Filtros f, String fecha, Map<String, Object> parametros) {
        List<String> partes = new ArrayList<>();
        agregar(partes, parametros, "e.rifa_id = :rifa", "rifa", f.rifaId());
        agregar(partes, parametros, "e.premio_id = :premio", "premio", f.premioId());
        agregar(partes, parametros, "e.usuario_id = :usuario", "usuario", f.usuarioId());
        agregar(partes, parametros, "c.cedula = :cedula", "cedula", f.cedula());
        agregar(partes, parametros, fecha + " >= :desde", "desde", f.desde() == null ? null : inicio(f.desde()));
        agregar(partes, parametros, fecha + " < :hasta", "hasta",
            f.hasta() == null ? null : inicio(f.hasta().plusDays(1)));
        return partes.isEmpty() ? " " : " WHERE " + String.join(" AND ", partes) + " ";
    }

    private static void agregar(List<String> partes, Map<String, Object> parametros, String condicion, String nombre,
                                Object valor) {
        if (valor != null) {
            partes.add(condicion);
            parametros.put(nombre, valor);
        }
    }

    private static Timestamp inicio(LocalDate dia) {
        return Timestamp.from(dia.atStartOfDay(TiempoConfig.ZONA_COLOMBIA).toInstant());
    }

    private static Object valor(ResultSet fila, int indice, Columna.Tipo tipo) throws SQLException {
        return switch (tipo) {
            case TEXTO -> fila.getString(indice);
            case CANTIDAD, BOLETA -> fila.getLong(indice);
            case FECHA -> fila.getObject(indice, LocalDate.class);
            case FECHA_HORA -> {
                Timestamp momento = fila.getTimestamp(indice);
                yield momento == null ? null : momento.toInstant();
            }
        };
    }
}
