package com.tiqueo.configuracion.config;

import java.util.concurrent.TimeUnit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.tiqueo.configuracion.RespaldosService;

/** Revisa cada minuto si falta el respaldo del día (RF-CFG-02); así también se hace si el equipo estuvo apagado. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "tiqueo.respaldos.automatico", havingValue = "true", matchIfMissing = true)
class TareasRespaldo {

    private final RespaldosService respaldos;

    TareasRespaldo(RespaldosService respaldos) {
        this.respaldos = respaldos;
    }

    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    void revisar() {
        respaldos.respaldarSiCorresponde();
    }
}
