package com.tiqueo.configuracion.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cómo se hacen los respaldos en este equipo (04_ARQUITECTURA §9.3).
 *
 * @param automatico {@code true} para hacer el respaldo diario
 * @param carpeta    carpeta por defecto, absoluta o relativa (texto: Spring no convierte bien una ruta relativa);
 *                   el administrador puede elegir otra en Configuración
 * @param programas  carpeta de {@code pg_dump}, {@code pg_restore} y {@code psql}; vacía si están en el PATH
 * @param prefijo    comando que va delante de cada programa; en desarrollo, {@code docker exec …}
 * @param servidor   servidor visto por esos programas; vacío para usar el de {@code spring.datasource.url}
 * @param puerto     puerto visto por esos programas; vacío para usar el de {@code spring.datasource.url}
 * @param plazo      tiempo máximo de cada programa
 */
@ConfigurationProperties("tiqueo.respaldos")
public record RespaldosProperties(@DefaultValue("true") boolean automatico, String carpeta, String programas,
                                  @DefaultValue List<String> prefijo, String servidor, Integer puerto,
                                  @DefaultValue("15m") Duration plazo) {
}
