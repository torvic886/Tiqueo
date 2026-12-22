package com.tiqueo.agente.boleta;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Dibuja la boleta a partir de los mismos bytes que recibiría la impresora, así que un comando equivocado también se
 * nota aquí. Solo entiende los comandos que usa {@link EscPos}; con cualquier otro falla. El tipo de letra es
 * parecido, no idéntico, al de la impresora.
 */
public final class VistaPrevia {

    private static final int MARGEN = 32;
    private static final int ALTO_MAXIMO = 4000;
    private static final int ANCHO_LETRA = 12;

    private final byte[] bytes;
    private final BufferedImage papel = new BufferedImage(EscPos.PUNTOS + 2 * MARGEN, ALTO_MAXIMO,
        BufferedImage.TYPE_BYTE_GRAY);
    private final Graphics2D g = papel.createGraphics();
    private final ByteArrayOutputStream linea = new ByteArrayOutputStream();
    private int i;
    private int y = MARGEN;
    private int ancho = 1;
    private int alto = 1;
    private boolean negrita;
    private boolean invertido;
    private int puntosQr = 3;
    private String qr = "";

    private VistaPrevia(byte[] bytes) {
        this.bytes = bytes;
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, papel.getWidth(), papel.getHeight());
    }

    public static BufferedImage dibujar(byte[] boleta) {
        return new VistaPrevia(boleta).interpretar();
    }

    private BufferedImage interpretar() {
        while (i < bytes.length) {
            int c = siguiente();
            switch (c) {
                case '\n' -> escribirLinea();
                case 0x1B -> esc(siguiente());
                case 0x1D -> gs(siguiente());
                case 0x1C -> exigir(siguiente() == '.', "FS");
                default -> linea.write(c);
            }
        }
        exigir(linea.size() == 0, "texto sin fin de línea");
        g.dispose();
        return papel.getSubimage(0, 0, papel.getWidth(), Math.min(y + MARGEN, ALTO_MAXIMO));
    }

    private void esc(int comando) {
        switch (comando) {
            case '@' -> { }
            case 't' -> exigir(siguiente() == 2, "página de códigos");
            case 'a' -> exigir(siguiente() == 1, "alineación");
            case 'E' -> negrita = siguiente() == 1;
            case 'd' -> y += siguiente() * (EscPos.ALTO_LETRA + 6);
            default -> exigir(false, "ESC " + comando);
        }
    }

    private void gs(int comando) {
        switch (comando) {
            case '!' -> {
                int tamano = siguiente();
                ancho = (tamano >> 4) + 1;
                alto = (tamano & 0x0F) + 1;
            }
            case 'B' -> invertido = siguiente() == 1;
            case 'v' -> {
                exigir(siguiente() == '0' && siguiente() == 0, "GS v");
                imagen(siguiente() | siguiente() << 8, siguiente() | siguiente() << 8);
            }
            case '(' -> {
                exigir(siguiente() == 'k', "GS (");
                codigoQr(siguiente() | siguiente() << 8);
            }
            case 'V' -> {
                exigir(siguiente() == 66 && siguiente() == 0, "GS V");
                y += 4 * EscPos.ALTO_LETRA;
                exigir(i == bytes.length, "datos después del corte");
            }
            default -> exigir(false, "GS " + comando);
        }
    }

    private void escribirLinea() {
        String texto = linea.toString(EscPos.LETRAS);
        linea.reset();
        int anchoCelda = ANCHO_LETRA * ancho;
        int altoLinea = EscPos.ALTO_LETRA * alto;
        int total = texto.length() * anchoCelda;
        exigir(total <= EscPos.PUNTOS, "línea más ancha que el papel: " + texto);
        int x = MARGEN + (EscPos.PUNTOS - total) / 2;
        if (invertido) {
            g.setColor(Color.BLACK);
            g.fillRect(x, y, total, altoLinea);
        }
        g.setColor(invertido ? Color.WHITE : Color.BLACK);
        g.setFont(new Font(Font.MONOSPACED, negrita ? Font.BOLD : Font.PLAIN, 20));
        FontMetrics medidas = g.getFontMetrics();
        AffineTransform normal = g.getTransform();
        for (int n = 0; n < texto.length(); n++) {
            g.translate(x + n * anchoCelda, y);
            g.scale(ancho * (double) ANCHO_LETRA / medidas.charWidth('0'), alto);
            g.drawString(texto.substring(n, n + 1), 0, 19);
            g.setTransform(normal);
        }
        y += altoLinea + 6;
    }

    private void imagen(int porFila, int filas) {
        exigir(porFila * 8 <= EscPos.PUNTOS, "imagen más ancha que el papel");
        int x0 = MARGEN + (EscPos.PUNTOS - porFila * 8) / 2;
        for (int fila = 0; fila < filas; fila++) {
            for (int columna = 0; columna < porFila; columna++) {
                int octeto = siguiente();
                for (int bit = 0; bit < 8; bit++) {
                    if ((octeto & 0x80 >> bit) != 0) {
                        papel.setRGB(x0 + columna * 8 + bit, y + fila, 0xFF000000);
                    }
                }
            }
        }
        y += filas + 6;
    }

    private void codigoQr(int largo) {
        int fin = i + largo;
        exigir(siguiente() == 49, "GS ( k");
        switch (siguiente()) {
            case 65, 69 -> { }
            case 67 -> puntosQr = siguiente();
            case 80 -> {
                siguiente();
                qr = new String(bytes, i, fin - i, StandardCharsets.US_ASCII);
            }
            case 81 -> {
                BufferedImage dibujo = EscPos.dibujarQr(qr, puntosQr);
                g.drawImage(dibujo, MARGEN + (EscPos.PUNTOS - dibujo.getWidth()) / 2, y, null);
                y += dibujo.getHeight() + 6;
            }
            default -> exigir(false, "función de QR");
        }
        i = fin;
    }

    private int siguiente() {
        exigir(i < bytes.length, "comando incompleto");
        return bytes[i++] & 0xFF;
    }

    private static void exigir(boolean condicion, String que) {
        if (!condicion) {
            throw new IllegalStateException("Comando ESC/POS no reconocido: " + que);
        }
    }
}
