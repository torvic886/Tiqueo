package com.tiqueo.clientes.infra;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.tiqueo.clientes.ClienteExistente;
import com.tiqueo.clientes.ImportacionClientes.Alta;
import com.tiqueo.clientes.ImportacionClientes.Cambio;
import com.tiqueo.clientes.dominio.DatosCliente;

/** Lectura y escritura de clientes en bloque: una sola sentencia por operación, aunque sean 50 000. */
@Repository
public class ImportacionClientesJdbc {

    private final JdbcClient jdbc;

    ImportacionClientesJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Permite leer y entregar boletas (FOR KEY SHARE de las FK), pero no registrar ni editar clientes. */
    public void bloquear() {
        jdbc.sql("LOCK TABLE clientes IN SHARE ROW EXCLUSIVE MODE").update();
    }

    public List<ClienteExistente> porCedulas(Collection<String> cedulas) {
        if (cedulas.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT id, cedula, nombres, apellidos, telefono, autoriza_datos_en IS NOT NULL AS autoriza, version
                  FROM clientes WHERE cedula = ANY(CAST(? AS text[]))""")
            .param(cedulas.toArray(String[]::new))
            .query((f, n) -> new ClienteExistente(f.getLong("id"), new DatosCliente(f.getString("cedula"),
                f.getString("nombres"), f.getString("apellidos"), f.getString("telefono")),
                f.getBoolean("autoriza"), f.getInt("version")))
            .list();
    }

    public int insertar(long importacionId, List<Alta> altas, long usuarioId, Instant ahora) {
        if (altas.isEmpty()) {
            return 0;
        }
        return jdbc.sql("""
                INSERT INTO clientes (cedula, nombres, apellidos, telefono, autoriza_datos_en, creado_en, creado_por,
                                      importacion_id, actualizado_en)
                SELECT f.cedula, f.nombres, f.apellidos, f.telefono, CASE WHEN f.autoriza THEN h.ahora END, h.ahora,
                       ?, ?, h.ahora
                  FROM unnest(CAST(? AS text[]), CAST(? AS text[]), CAST(? AS text[]), CAST(? AS text[]),
                              CAST(? AS boolean[])) AS f(cedula, nombres, apellidos, telefono, autoriza),
                       (SELECT CAST(? AS timestamptz) AS ahora) h""")
            .param(usuarioId).param(importacionId)
            .param(textos(altas, a -> a.datos().cedula())).param(textos(altas, a -> a.datos().nombres()))
            .param(textos(altas, a -> a.datos().apellidos())).param(textos(altas, a -> a.datos().telefono()))
            .param(altas.stream().map(Alta::autorizaDatos).toArray(Boolean[]::new))
            .param(Timestamp.from(ahora)).update();
    }

    /** Solo cambia el cliente si sigue en la versión que se mostró. La autorización se agrega, nunca se quita. */
    public int actualizar(List<Cambio> cambios, Instant ahora) {
        if (cambios.isEmpty()) {
            return 0;
        }
        return jdbc.sql("""
                UPDATE clientes c
                   SET nombres = f.nombres, apellidos = f.apellidos, telefono = f.telefono,
                       autoriza_datos_en = coalesce(c.autoriza_datos_en, CASE WHEN f.autoriza THEN h.ahora END),
                       actualizado_en = h.ahora, version = c.version + 1
                  FROM unnest(CAST(? AS bigint[]), CAST(? AS int[]), CAST(? AS text[]), CAST(? AS text[]),
                              CAST(? AS text[]), CAST(? AS boolean[]))
                         AS f(id, version, nombres, apellidos, telefono, autoriza),
                       (SELECT CAST(? AS timestamptz) AS ahora) h
                 WHERE c.id = f.id AND c.version = f.version""")
            .param(cambios.stream().map(c -> c.cliente().id()).toArray(Long[]::new))
            .param(cambios.stream().map(c -> c.cliente().version()).toArray(Integer[]::new))
            .param(textos(cambios, c -> c.datos().nombres())).param(textos(cambios, c -> c.datos().apellidos()))
            .param(textos(cambios, c -> c.datos().telefono()))
            .param(cambios.stream().map(Cambio::autorizaDatos).toArray(Boolean[]::new))
            .param(Timestamp.from(ahora)).update();
    }

    private static <T> String[] textos(List<T> filas, Function<T, String> campo) {
        return filas.stream().map(campo).toArray(String[]::new);
    }
}
