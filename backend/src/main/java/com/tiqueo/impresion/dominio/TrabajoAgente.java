package com.tiqueo.impresion.dominio;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Lo que recibe el agente para armar una boleta (04_ARQUITECTURA §7). El QR ya viene firmado: el agente nunca
 * conoce la clave. En una PRUEBA los datos son de ejemplo y el QR no es de una boleta.
 */
public record TrabajoAgente(long trabajoId, String tipo, int copia, String encabezado, String rifa, String premio,
                            String numero, String cliente, String cedula, LocalDate fechaSorteo, Instant entregadaEn,
                            String autorizacion, String mensaje, String qr, Long logoVersion) {
}
