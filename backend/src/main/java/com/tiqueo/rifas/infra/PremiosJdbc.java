package com.tiqueo.rifas.infra;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Imagen y orden de los premios. Fuera de la entidad para que las listas nunca carguen las imágenes. */
@Repository
public class PremiosJdbc {

    private final JdbcClient jdbc;

    PremiosJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Set<Long> conImagen(long rifaId) {
        return new HashSet<>(jdbc.sql("SELECT id FROM premios WHERE rifa_id = ? AND imagen IS NOT NULL")
            .param(rifaId).query(Long.class).list());
    }

    public Optional<byte[]> imagen(long rifaId, long premioId) {
        return jdbc.sql("SELECT imagen FROM premios WHERE id = ? AND rifa_id = ? AND imagen IS NOT NULL")
            .param(premioId).param(rifaId).query((fila, n) -> fila.getBytes("imagen")).optional();
    }

    /** {@code false} si el premio no está en la rifa o ya no tiene esa versión. */
    public boolean guardarImagen(long rifaId, long premioId, byte[] imagen, int version) {
        return jdbc.sql("""
                UPDATE premios SET imagen = :imagen, actualizado_en = now(), version = version + 1
                 WHERE id = :premio AND rifa_id = :rifa AND version = :version""")
            .param("imagen", imagen, java.sql.Types.BINARY).param("premio", premioId).param("rifa", rifaId)
            .param("version", version).update() == 1;
    }

    /** Los premios indicados quedan 1, 2, 3…; los demás de la rifa (retirados) van después, como estaban. */
    public void ordenar(long rifaId, List<Long> premios) {
        jdbc.sql("""
                UPDATE premios p SET orden = nuevo.orden
                  FROM (SELECT x.id, row_number() OVER (ORDER BY d.posicion NULLS LAST, x.orden) AS orden
                          FROM premios x
                          LEFT JOIN unnest(CAST(:premios AS bigint[])) WITH ORDINALITY AS d(id, posicion) ON d.id = x.id
                         WHERE x.rifa_id = :rifa) nuevo
                 WHERE nuevo.id = p.id AND p.orden <> nuevo.orden""")
            .param("premios", premios.toArray(Long[]::new)).param("rifa", rifaId).update();
    }
}
