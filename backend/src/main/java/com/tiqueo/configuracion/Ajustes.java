package com.tiqueo.configuracion;

import java.time.Instant;

/**
 * Ajustes generales y de la boleta (RF-CFG-01).
 *
 * @param nombreVisible           nombre que encabeza la boleta
 * @param mensajeAgradecimiento   texto al pie de la boleta
 * @param confirmarCantidadMayorA cantidad desde la que Generar pide confirmar
 * @param logoActualizadoEn       cuándo se cambió el logo; {@code null} si no hay
 */
public record Ajustes(String nombreVisible, String mensajeAgradecimiento, int confirmarCantidadMayorA,
                      Instant logoActualizadoEn) {
}
