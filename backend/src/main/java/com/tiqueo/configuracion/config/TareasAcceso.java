package com.tiqueo.configuracion.config;

import java.util.concurrent.TimeUnit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.tiqueo.configuracion.AccesoRedService;

/** Abre el acceso al arrancar, si estaba activado, y lo mantiene cuando cambia la red del equipo. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "tiqueo.acceso.vigilar", havingValue = "true", matchIfMissing = true)
class TareasAcceso {

    private final AccesoRedService acceso;

    TareasAcceso(AccesoRedService acceso) {
        this.acceso = acceso;
    }

    @Scheduled(initialDelay = 2, fixedDelay = 60, timeUnit = TimeUnit.SECONDS)
    void revisar() {
        acceso.revisar();
    }
}
