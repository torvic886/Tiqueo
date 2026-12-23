package com.tiqueo.agente.boleta;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

/** Comandos ESC/POS para una boleta que se envía dibujada: papel de 80 mm, 576 puntos de ancho, 8 puntos por mm. */
final class EscPos {

    static final int PUNTOS = 576;
    /** La imagen se envía en franjas: así cabe en la memoria de cualquier impresora. */
    private static final int ALTO_FRANJA = 256;

    private static final int ESC = 0x1B;
    private static final int GS = 0x1D;

    private EscPos() {
    }

    /** Reinicia la impresora, dibuja la imagen (lo oscuro se imprime), avanza hasta la cuchilla y corta. */
    static byte[] imprimir(BufferedImage imagen) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(imagen.getHeight() * PUNTOS / 8 + 64);
        poner(bytes, ESC, '@');
        for (int y = 0; y < imagen.getHeight(); y += ALTO_FRANJA) {
            franja(bytes, imagen, y, Math.min(ALTO_FRANJA, imagen.getHeight() - y));
        }
        poner(bytes, GS, 'V', 66, 0);
        return bytes.toByteArray();
    }

    private static void franja(ByteArrayOutputStream bytes, BufferedImage imagen, int desde, int alto) {
        int porFila = (imagen.getWidth() + 7) / 8;
        poner(bytes, GS, 'v', '0', 0, porFila & 0xFF, porFila >> 8, alto & 0xFF, alto >> 8);
        for (int y = desde; y < desde + alto; y++) {
            for (int i = 0; i < porFila; i++) {
                int octeto = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int x = i * 8 + bit;
                    if (x < imagen.getWidth() && (imagen.getRGB(x, y) & 0xFF) < 128) {
                        octeto |= 0x80 >> bit;
                    }
                }
                bytes.write(octeto);
            }
        }
    }

    private static void poner(ByteArrayOutputStream bytes, int... valores) {
        for (int valor : valores) {
            bytes.write(valor);
        }
    }
}
