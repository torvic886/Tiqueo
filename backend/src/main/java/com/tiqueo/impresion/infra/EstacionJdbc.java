package com.tiqueo.impresion.infra;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Tabla {@code estaciones_impresion} (03_MODELO_DATOS §3.8). Hoy hay una sola: la de este equipo. */
@Repository
public class EstacionJdbc {

    private static final String LOCAL = "Local";

    private final JdbcClient jdbc;

    EstacionJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Estacion(long id, String tokenHash, String impresora) {
    }

    public Optional<Estacion> local() {
        return jdbc.sql("SELECT id, token_hash, impresora_nombre FROM estaciones_impresion WHERE nombre = ? AND activa")
            .param(LOCAL)
            .query((f, n) -> new Estacion(f.getLong(1), f.getString(2), f.getString(3))).optional();
    }

    public void guardarToken(String hash) {
        jdbc.sql("""
                INSERT INTO estaciones_impresion (nombre, token_hash) VALUES (?, ?)
                ON CONFLICT (nombre) DO UPDATE SET token_hash = excluded.token_hash, activa = true""")
            .param(LOCAL).param(hash).update();
    }

    public void elegirImpresora(String nombre) {
        jdbc.sql("UPDATE estaciones_impresion SET impresora_nombre = ? WHERE nombre = ?")
            .param(nombre).param(LOCAL).update();
    }
}
