package com.tiqueo.soporte;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import com.tiqueo.compartido.TiempoConfig;

/** Reloj que las pruebas pueden adelantar (08_PLAN_PRUEBAS §1.4). */
public final class RelojPrueba extends Clock {

    private Instant ahora;

    public RelojPrueba(Instant inicio) {
        this.ahora = inicio;
    }

    public synchronized void adelantar(Duration duracion) {
        ahora = ahora.plus(duracion);
    }

    public synchronized void fijar(Instant instante) {
        ahora = instante;
    }

    @Override
    public synchronized Instant instant() {
        return ahora;
    }

    @Override
    public ZoneId getZone() {
        return TiempoConfig.ZONA_COLOMBIA;
    }

    @Override
    public Clock withZone(ZoneId zona) {
        return this;
    }
}
