package com.tiqueo.firma.infra;

import java.security.SecureRandom;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Claves HMAC de la tabla {@code claves_firma} (03_MODELO_DATOS §3.12). */
@Repository
public class ClavesFirmaJdbc {

    private static final SecureRandom AZAR = new SecureRandom();

    private final JdbcClient jdbc;

    ClavesFirmaJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Clave(long id, byte[] bytes) {
    }

    /** La clave activa; si todavía no existe ninguna, la crea con 32 bytes aleatorios. */
    public Clave activa() {
        Optional<Clave> existente = buscarActiva();
        if (existente.isPresent()) {
            return existente.get();
        }
        byte[] nueva = new byte[32];
        AZAR.nextBytes(nueva);
        // Si otra petición la creó al mismo tiempo, el índice único parcial lo impide y se usa la suya.
        jdbc.sql("INSERT INTO claves_firma (clave, activa) VALUES (?, true) ON CONFLICT (activa) WHERE activa DO NOTHING")
            .param(nueva).update();
        return buscarActiva().orElseThrow();
    }

    public Optional<Clave> porId(long id) {
        return jdbc.sql("SELECT id, clave FROM claves_firma WHERE id = ?").param(id)
            .query((fila, n) -> new Clave(fila.getLong("id"), fila.getBytes("clave"))).optional();
    }

    private Optional<Clave> buscarActiva() {
        return jdbc.sql("SELECT id, clave FROM claves_firma WHERE activa")
            .query((fila, n) -> new Clave(fila.getLong("id"), fila.getBytes("clave"))).optional();
    }
}
