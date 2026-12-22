package com.tiqueo.agente.boleta;

import java.awt.image.BufferedImage;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import com.tiqueo.agente.Trabajo;

/**
 * Diseño de la boleta (RF-BOL-01 a 03). El papel es lo que se sortea: el número, el nombre y la cédula deben leerse
 * a simple vista al sacarlo de la urna.
 *
 * @param qrComoImagen enviar el QR como imagen en lugar de pedírselo a la impresora
 */
public record Plantilla(boolean qrComoImagen) {

    private static final ZoneId COLOMBIA = ZoneId.of("America/Bogota");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        .withZone(COLOMBIA);
    private static final int PUNTOS_QR = 6;
    private static final int AUMENTO_MAXIMO_NUMERO = 6;

    /** @param logo imagen en blanco y negro; {@code null} si no hay */
    public byte[] armar(Trabajo t, BufferedImage logo) {
        EscPos p = new EscPos().iniciar();
        if (t.esReimpresion()) {
            p.destacado("REIMPRESIÓN n.º " + t.copia()).avanzar(1);
        } else if (t.esPrueba()) {
            p.destacado("PRUEBA").texto("Este papel no participa en ninguna rifa").avanzar(1);
        }
        if (logo != null) {
            p.imagen(logo);
        }
        p.texto(t.encabezado(), 2, 2, true)
            .linea()
            .texto(t.rifa(), 1, 2, true)
            .texto("Premio")
            .texto(t.premio(), 2, 2, true)
            .linea()
            .texto("NÚMERO");
        int aumento = Math.clamp(EscPos.COLUMNAS / t.numero().length(), 1, AUMENTO_MAXIMO_NUMERO);
        p.texto(t.numero(), aumento, aumento, true)
            .linea()
            .texto(t.cliente(), 2, 2, true)
            .texto("CC " + t.cedula(), 2, 2, true)
            .linea()
            .texto("Fecha del sorteo: " + FECHA.format(t.fechaSorteo()), 1, 1, true)
            .texto("Entregada: " + FECHA_HORA.format(t.entregadaEn()));
        if (t.autorizacion() != null && !t.autorizacion().isBlank()) {
            p.texto("Autorización: " + t.autorizacion());
        }
        p.avanzar(1);
        if (qrComoImagen) {
            p.qrImagen(t.qr(), PUNTOS_QR);
        } else {
            p.qrNativo(t.qr(), PUNTOS_QR);
        }
        // Los lectores necesitan un margen en blanco alrededor del QR.
        p.avanzar(1).texto("Código verificable · copia " + t.copia());
        if (t.mensaje() != null && !t.mensaje().isBlank()) {
            p.avanzar(1).texto(t.mensaje(), 1, 2, true);
        }
        return p.avanzar(1).cortar();
    }
}
