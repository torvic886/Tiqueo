package com.tiqueo.compartido;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Reloj inyectable: las pruebas controlan la hora (vencimientos de sesión, bloqueos, impresión).
 * Ver 08_PLAN_PRUEBAS §1.4.
 */
@Configuration(proxyBeanMethods = false)
public class TiempoConfig {

    public static final ZoneId ZONA_COLOMBIA = ZoneId.of("America/Bogota");

    @Bean
    Clock clock() {
        return Clock.system(ZONA_COLOMBIA);
    }
}
