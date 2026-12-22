package com.tiqueo.configuracion.infra;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

/** La consulta real a este equipo: solo lee, no cambia nada. */
class RedLocalTest {

    private final RedLocal red = new RedLocal();

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void windowsRespondeElEstadoDelFirewall() {
        RedLocal.Firewall firewall = red.firewall();
        assertThat(firewall.publica()).isNotNull();
        assertThat(firewall.regla()).isNotNull();
    }

    @Test
    void soloDevuelveDireccionesPrivadas() {
        assertThat(red.direcciones()).allMatch(ip -> ip.matches("(10|172|192)\\..*"));
        assertThat(red.equipo()).matches("[a-z0-9-]*");
    }
}
