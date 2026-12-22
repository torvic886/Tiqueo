package com.tiqueo.agente;

import java.time.Instant;
import java.time.LocalDate;

/** Boleta que Tiqueo pide imprimir (POST /api/agente/trabajos/tomar). El QR ya viene firmado. */
public record Trabajo(long trabajoId, String tipo, int copia, String encabezado, String rifa, String premio,
                      String numero, String cliente, String cedula, LocalDate fechaSorteo, Instant entregadaEn,
                      String autorizacion, String mensaje, String qr, Long logoVersion) {

    public boolean esReimpresion() {
        return "REIMPRESION".equals(tipo);
    }

    public boolean esPrueba() {
        return "PRUEBA".equals(tipo);
    }
}
