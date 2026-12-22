package com.tiqueo.configuracion.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Acceso desde otros dispositivos de la red local (D-36, D-37).
 *
 * @param puerto    puerto HTTPS
 * @param direccion dirección en la que se escucha; {@code 0.0.0.0} para toda la red
 * @param carpeta   dónde se guarda la autoridad de certificación de este equipo; nunca entra en los respaldos
 * @param vigilar   revisar cada minuto si cambió la dirección del equipo o el certificado está por vencer
 */
@ConfigurationProperties("tiqueo.acceso")
public record AccesoProperties(@DefaultValue("8443") int puerto, @DefaultValue("0.0.0.0") String direccion,
                               String carpeta, @DefaultValue("true") boolean vigilar) {
}
