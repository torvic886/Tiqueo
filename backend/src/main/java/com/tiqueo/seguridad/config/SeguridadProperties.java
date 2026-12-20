package com.tiqueo.seguridad.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Parámetros de seguridad aprobados (RF-SEG-06, D-33).
 *
 * @param sesionMaxima     duración máxima de una sesión, aunque haya actividad
 * @param intentosMaximos  intentos fallidos antes de bloquear al usuario
 * @param bloqueo          duración del bloqueo
 * @param vigenciaPasswordTemporal minutos que dura una contraseña temporal sin usar (D-42)
 * @param intentosPorIp    intentos de inicio de sesión fallidos permitidos desde una misma dirección IP
 * @param ventanaIp        periodo en que se cuentan esos intentos
 */
@ConfigurationProperties("tiqueo.seguridad")
public record SeguridadProperties(Duration sesionMaxima, int intentosMaximos, Duration bloqueo,
                                  Duration vigenciaPasswordTemporal, int intentosPorIp, Duration ventanaIp) {
}
