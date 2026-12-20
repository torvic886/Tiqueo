package com.tiqueo.impresion.infra;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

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

    /** Estado del trabajo más reciente de cada boleta. */
    public Map<Long, String> estadoMasReciente(Collection<Long> boletas) {
        Map<Long, String> estados = new HashMap<>();
        if (boletas.isEmpty()) {
            return estados;
        }
        jdbc.sql("""
                SELECT DISTINCT ON (boleta_id) boleta_id, estado
                  FROM trabajos_impresion WHERE boleta_id IN (:boletas)
                 ORDER BY boleta_id, id DESC""")
            .param("boletas", boletas)
            .query((fila, n) -> estados.put(fila.getLong("boleta_id"), fila.getString("estado")))
            .list();
        return estados;
    }
}
