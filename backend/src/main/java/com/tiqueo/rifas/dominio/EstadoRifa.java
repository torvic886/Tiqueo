package com.tiqueo.rifas.dominio;

import java.util.EnumSet;
import java.util.Set;

/**
 * Ciclo de vida de una rifa (RN-RIF-02, 05_FLUJOS F7). SORTEADA no se elige a mano: se alcanza al registrar
 * el ganador de todos los premios (F8).
 */
public enum EstadoRifa {
    BORRADOR, ACTIVA, CERRADA, SORTEADA, CANCELADA;

    /** Estados a los que el administrador puede llevar la rifa desde este. */
    public Set<EstadoRifa> transicionesManuales() {
        return switch (this) {
            case BORRADOR -> EnumSet.of(ACTIVA, CANCELADA);
            case ACTIVA -> EnumSet.of(CERRADA, CANCELADA);
            case CERRADA -> EnumSet.of(ACTIVA, CANCELADA);
            case SORTEADA, CANCELADA -> EnumSet.noneOf(EstadoRifa.class);
        };
    }

    /** Las rifas sorteadas o canceladas ya no se editan. */
    public boolean editable() {
        return this != SORTEADA && this != CANCELADA;
    }

    public String etiqueta() {
        return switch (this) {
            case BORRADOR -> "en borrador";
            case ACTIVA -> "activa";
            case CERRADA -> "cerrada";
            case SORTEADA -> "sorteada";
            case CANCELADA -> "cancelada";
        };
    }
}
