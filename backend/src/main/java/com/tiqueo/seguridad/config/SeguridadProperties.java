package com.tiqueo.seguridad.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Parámetros de seguridad aprobados (RF-SEG-06, D-33).
 *
 * @param sesionMaxima     duración máxima de una sesión, aunque haya actividad
 * @param intentosMaximos  intentos fallidos antes de bloquear al usuario
 * @param bloqueo          duración del bloqueo
 */
@ConfigurationProperties("tiqueo.seguridad")
public record SeguridadProperties(Duration sesionMaxima, int intentosMaximos, Duration bloqueo) {
}
