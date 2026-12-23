package com.tiqueo.agente.boleta;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.tiqueo.agente.Trabajo;

/**
 * Diseño de la boleta (RF-BOL-01 a 03). El papel es lo que se sortea: el número, el nombre y la cédula deben leerse a
 * simple vista al sacarlo de la urna. Para gastar poco papel, los datos van a la izquierda y el QR a la derecha.
 *
 * <p>Se dibuja completa y se envía como imagen: las tildes y el QR no dependen de cada impresora. La vista previa de
 * Configuración (boleta.page) repite estas medidas; si cambian aquí, hay que cambiarlas allá.
 */
public final class Plantilla {

    private static final ZoneId COLOMBIA = ZoneId.of("America/Bogota");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        .withZone(COLOMBIA);

    private static final int ANCHO = EscPos.PUNTOS;
    private static final int ALTO_LIENZO = 3000;
    /** 0,75 mm por módulo: lo lee cualquier celular. */
    private static final int PUNTOS_QR = 6;
    /** Los lectores necesitan cuatro módulos en blanco alrededor del QR. */
    private static final int BLANCO_QR = 4 * PUNTOS_QR;
    private static final int ALTO_LOGO = 96;
    /** Un logo más ancho va encima del nombre, no a su lado. */
    private static final int ANCHO_LOGO_AL_LADO = 240;

    /** @param logo imagen en blanco y negro; {@code null} si no hay */
    public byte[] armar(Trabajo t, BufferedImage logo) {
        return EscPos.imprimir(dibujar(t, logo));
    }

    private static BufferedImage dibujar(Trabajo t, BufferedImage logo) {
        BufferedImage lienzo = new BufferedImage(ANCHO, ALTO_LIENZO, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = lienzo.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, ANCHO, ALTO_LIENZO);
            g.setColor(Color.BLACK);
            int y = marca(g, t);
            y = encabezado(g, t, logo, y);
            g.setStroke(new BasicStroke(2));
            g.drawLine(0, y + 7, ANCHO, y + 7);
            y = cuerpo(g, t, y + 14);
            y = pie(g, t, y + 4);
            return lienzo.getSubimage(0, 0, ANCHO, y);
        } finally {
            g.dispose();
        }
    }

    private static int marca(Graphics2D g, Trabajo t) {
        if (t.esReimpresion()) {
            return franja(g, "REIMPRESIÓN n.º " + t.copia());
        }
        if (t.esPrueba()) {
            return franja(g, "PRUEBA · No participa en ninguna rifa");
        }
        return 0;
    }

    /** Letras blancas sobre una franja negra. */
    private static int franja(Graphics2D g, String texto) {
        g.fillRect(0, 0, ANCHO, 40);
        g.setColor(Color.WHITE);
        texto(g, texto, 28, 20, 1, true, 0, ANCHO, 4, true);
        g.setColor(Color.BLACK);
        return 48;
    }

    private static int encabezado(Graphics2D g, Trabajo t, BufferedImage logo, int arriba) {
        int x = 0;
        int y = arriba;
        int altoLogo = 0;
        if (logo != null) {
            double escala = Math.min(1, Math.min((double) ALTO_LOGO / logo.getHeight(),
                (double) ANCHO / logo.getWidth()));
            int ancho = (int) Math.round(logo.getWidth() * escala);
            altoLogo = (int) Math.round(logo.getHeight() * escala);
            if (ancho > ANCHO_LOGO_AL_LADO) {
                g.drawImage(logo, (ANCHO - ancho) / 2, y, ancho, altoLogo, null);
                y += altoLogo + 4;
                altoLogo = 0;
            } else {
                g.drawImage(logo, 0, y, ancho, altoLogo, null);
                x = ancho + 16;
            }
        }
        int fin = texto(g, t.encabezado(), 34, 24, 1, true, x, ANCHO - x, y, true);
        fin = texto(g, t.rifa(), 28, 22, 2, false, x, ANCHO - x, fin, true);
        return Math.max(fin, y + altoLogo);
    }

    private static int cuerpo(Graphics2D g, Trabajo t, int arriba) {
        BitMatrix qr = qr(t.qr());
        int lado = qr.getWidth() * PUNTOS_QR;
        int xQr = ANCHO - lado;
        // La raya de arriba y el texto del pie quedan fuera del blanco que necesita el QR.
        int yQr = arriba - 7 + BLANCO_QR;
        for (int fila = 0; fila < qr.getHeight(); fila++) {
            for (int columna = 0; columna < qr.getWidth(); columna++) {
                if (qr.get(columna, fila)) {
                    g.fillRect(xQr + columna * PUNTOS_QR, yQr + fila * PUNTOS_QR, PUNTOS_QR, PUNTOS_QR);
                }
            }
        }
        int ancho = xQr - BLANCO_QR;
        int y = texto(g, t.numero(), 100, 40, 1, true, 0, ancho, arriba, false);
        y = texto(g, t.cliente(), 32, 24, 3, true, 0, ancho, y, false);
        y = texto(g, "CC " + t.cedula(), 32, 24, 1, true, 0, ancho, y, false);
        y = texto(g, "Premio: " + t.premio(), 26, 22, 3, false, 0, ancho, y + 4, false);
        return Math.max(y, yQr + lado + BLANCO_QR - 4);
    }

    private static int pie(Graphics2D g, Trabajo t, int arriba) {
        int y = texto(g, "Sorteo: " + FECHA.format(t.fechaSorteo()) + " · Entregada: "
            + FECHA_HORA.format(t.entregadaEn()), 22, 18, 1, false, 0, ANCHO, arriba, true);
        if (tiene(t.autorizacion())) {
            y = texto(g, "Autorización: " + t.autorizacion(), 20, 18, 2, false, 0, ANCHO, y, true);
        }
        if (tiene(t.mensaje())) {
            y = texto(g, t.mensaje(), 24, 20, 2, true, 0, ANCHO, y, true);
        }
        return y;
    }

    private static boolean tiene(String texto) {
        return texto != null && !texto.isBlank();
    }

    /**
     * Escribe un texto y devuelve dónde sigue el siguiente. Reduce la letra hasta {@code minimo} para que quepa en
     * {@code lineas}; si aun así no cabe, usa las líneas que hagan falta: nunca se recorta un dato.
     */
    private static int texto(Graphics2D g, String texto, int tamano, int minimo, int lineas, boolean negrita, int x,
                             int ancho, int arriba, boolean centrado) {
        String limpio = texto.replaceAll("[\\p{Cntrl}\\s]+", " ").strip();
        int puntos = tamano;
        List<String> partes;
        FontMetrics medidas;
        while (true) {
            g.setFont(new Font(Font.SANS_SERIF, negrita ? Font.BOLD : Font.PLAIN, puntos));
            medidas = g.getFontMetrics();
            partes = repartir(limpio, medidas, ancho);
            if (partes.size() <= lineas || puntos <= minimo) {
                break;
            }
            puntos -= 2;
        }
        int altoLinea = Math.round(puntos * 1.14f);
        int y = arriba;
        for (String parte : partes) {
            int xTexto = centrado ? x + (ancho - medidas.stringWidth(parte)) / 2 : x;
            g.drawString(parte, xTexto, y + Math.round(puntos * 0.92f));
            y += altoLinea;
        }
        return y;
    }

    /** Reparte sin partir palabras, salvo una que no quepa sola. */
    static List<String> repartir(String texto, FontMetrics medidas, int ancho) {
        List<String> lineas = new ArrayList<>();
        String resto = texto;
        while (medidas.stringWidth(resto) > ancho) {
            int cabe = 1;
            while (medidas.stringWidth(resto.substring(0, cabe + 1)) <= ancho) {
                cabe++;
            }
            int corte = resto.lastIndexOf(' ', cabe);
            if (corte <= 0) {
                corte = cabe;
            }
            lineas.add(resto.substring(0, corte));
            resto = resto.substring(corte).stripLeading();
        }
        lineas.add(resto);
        return lineas;
    }

    private static BitMatrix qr(String contenido) {
        try {
            return new QRCodeWriter().encode(contenido, BarcodeFormat.QR_CODE, 0, 0,
                Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 0));
        } catch (WriterException e) {
            throw new IllegalArgumentException("El QR no se pudo dibujar", e);
        }
    }
}
