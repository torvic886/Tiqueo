package com.tiqueo.rifas.infra;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Consulta de solo lectura sobre {@code ganadores}, sin depender del módulo de sorteo. */
@Repository
public class GanadoresDeRifaJdbc {

    private final JdbcClient jdbc;

    GanadoresDeRifaJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean tieneGanadores(long rifaId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM ganadores WHERE rifa_id = ?)").param(rifaId)
            .query(Boolean.class).single();
    }
}
