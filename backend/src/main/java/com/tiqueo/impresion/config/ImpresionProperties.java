package com.tiqueo.impresion.config;

import java.nio.file.Path;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cola y agente de impresión (04_ARQUITECTURA §7).
 *
 * @param token       archivo donde Tiqueo deja el token que usa el agente
 * @param plazo       tiempo sin respuesta tras el cual un trabajo vuelve a la cola (RN-PRN-02)
 * @param sinContacto tiempo sin noticias del agente para mostrarlo desconectado (RF-PRN-08)
 */
@ConfigurationProperties("tiqueo.impresion")
public record ImpresionProperties(String token, @DefaultValue("60s") Duration plazo,
                                  @DefaultValue("15s") Duration sinContacto) {

    /** Es texto y no {@code Path} porque Spring no convierte rutas relativas de archivos que aún no existen. */
    public Path archivoToken() {
        return Path.of(token);
    }
}
