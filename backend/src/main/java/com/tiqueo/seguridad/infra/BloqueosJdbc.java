package com.tiqueo.seguridad.infra;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Bloqueos transaccionales de PostgreSQL (no requieren permisos especiales). */
@Repository
public class BloqueosJdbc {

    private static final long CLAVE_CONFIGURACION_INICIAL = 7_311_001L;
    private static final long CLAVE_ROLES = 7_311_002L;

    private final JdbcClient jdbc;

    BloqueosJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Evita que dos peticiones simultáneas creen dos administradores iniciales.
     * El bloqueo se libera al terminar la transacción.
     */
    public void bloquearConfiguracionInicial() {
        bloquear(CLAVE_CONFIGURACION_INICIAL);
    }

    /**
     * Serializa los cambios de rol y de estado de los usuarios, para que dos administradores no puedan
     * desactivarse el uno al otro al mismo tiempo y dejar Tiqueo sin administrador activo.
     */
    public void bloquearCambiosDeRoles() {
        bloquear(CLAVE_ROLES);
    }

    private void bloquear(long clave) {
        jdbc.sql("SELECT 1 FROM pg_advisory_xact_lock(:clave)")
            .param("clave", clave)
            .query(Integer.class)
            .single();
    }
}
