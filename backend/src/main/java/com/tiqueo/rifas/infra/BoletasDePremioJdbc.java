package com.tiqueo.rifas.infra;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Consulta de solo lectura sobre {@code boletas} para aplicar RN-RIF-04 sin depender del módulo de entregas. */
@Repository
public class BoletasDePremioJdbc {

    private final JdbcClient jdbc;

    BoletasDePremioJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean tieneBoletas(long premioId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM boletas WHERE premio_id = ?)").param(premioId)
            .query(Boolean.class).single();
    }
}
