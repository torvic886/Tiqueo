package com.tiqueo.rifas.infra;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.tiqueo.rifas.RifasService.BoletasPremio;
import com.tiqueo.rifas.RifasService.Resumen;

/** Consultas de solo lectura sobre {@code boletas} (RN-RIF-04, RF-RIF-06) sin depender del módulo de entregas. */
@Repository
public class BoletasDeRifaJdbc {

    private final JdbcClient jdbc;

    BoletasDeRifaJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean premioConBoletas(long premioId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM boletas WHERE premio_id = ?)").param(premioId)
            .query(Boolean.class).single();
    }

    /** Los participantes son los clientes con alguna boleta vigente, como en Reportes. */
    public Resumen resumen(long rifaId) {
        List<BoletasPremio> porPremio = jdbc.sql("""
                SELECT premio_id, count(*) AS entregadas, count(*) FILTER (WHERE estado = 'ANULADA') AS anuladas
                  FROM boletas WHERE rifa_id = ? GROUP BY premio_id ORDER BY premio_id""")
            .param(rifaId)
            .query((f, n) -> new BoletasPremio(f.getLong("premio_id"), f.getLong("entregadas"), f.getLong("anuladas")))
            .list();
        long participantes = jdbc.sql(
                "SELECT count(DISTINCT cliente_id) FROM boletas WHERE rifa_id = ? AND estado = 'EMITIDA'")
            .param(rifaId).query(Long.class).single();
        return new Resumen(porPremio.stream().mapToLong(BoletasPremio::entregadas).sum(),
            porPremio.stream().mapToLong(BoletasPremio::anuladas).sum(), participantes, porPremio);
    }
}
