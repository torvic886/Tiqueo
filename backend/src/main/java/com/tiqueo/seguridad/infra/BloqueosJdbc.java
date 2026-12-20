package com.tiqueo.seguridad.infra;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Bloqueos transaccionales de PostgreSQL (no requieren permisos especiales). */
@Repository
public class BloqueosJdbc {

    private static final long CLAVE_CONFIGURACION_INICIAL = 7_311_001L;

    private final JdbcClient jdbc;

    BloqueosJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Evita que dos peticiones simultáneas creen dos administradores iniciales.
     * El bloqueo se libera al terminar la transacción.
     */
    public void bloquearConfiguracionInicial() {
        jdbc.sql("SELECT 1 FROM pg_advisory_xact_lock(:clave)")
            .param("clave", CLAVE_CONFIGURACION_INICIAL)
            .query(Integer.class)
            .single();
    }
}
