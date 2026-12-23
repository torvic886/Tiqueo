package com.tiqueo.agente.boleta;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Dibuja el papel a partir de los mismos bytes que recibiría la impresora, así que un comando equivocado también se
 * nota aquí. Solo entiende los comandos que usa {@link EscPos}; con cualquier otro falla.
 */
public final class VistaPrevia {

    /** Orilla de 4 mm que la impresora no alcanza a cada lado del papel de 80 mm. */
    static final int MARGEN = 32;
    /** Papel que queda entre el cabezal y la cuchilla: sale en blanco en todas las boletas. */
    static final int HASTA_LA_CUCHILLA = 96;
    private static final int ALTO_MAXIMO = 4000;

    private final byte[] bytes;
    private final BufferedImage papel = new BufferedImage(EscPos.PUNTOS + 2 * MARGEN, ALTO_MAXIMO,
        BufferedImage.TYPE_BYTE_BINARY);
    private int i;
    private int y;

    private VistaPrevia(byte[] bytes) {
        this.bytes = bytes;
        Graphics2D g = papel.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, papel.getWidth(), papel.getHeight());
        g.dispose();
    }

    public static BufferedImage dibujar(byte[] boleta) {
        return new VistaPrevia(boleta).interpretar();
    }

    private BufferedImage interpretar() {
        exigir(siguiente() == 0x1B && siguiente() == '@', "la boleta debe empezar reiniciando la impresora");
        while (true) {
            exigir(siguiente() == 0x1D, "se esperaba GS");
            int comando = siguiente();
            if (comando == 'V') {
                exigir(siguiente() == 66 && siguiente() == 0, "GS V");
                exigir(i == bytes.length, "datos después del corte");
                return papel.getSubimage(0, 0, papel.getWidth(), y + HASTA_LA_CUCHILLA);
            }
            exigir(comando == 'v' && siguiente() == '0' && siguiente() == 0, "GS " + comando);
            franja(siguiente() | siguiente() << 8, siguiente() | siguiente() << 8);
        }
    }

    private void franja(int porFila, int filas) {
        exigir(porFila * 8 <= EscPos.PUNTOS, "imagen más ancha que el papel");
        exigir(y + filas + HASTA_LA_CUCHILLA <= ALTO_MAXIMO, "boleta demasiado larga");
        for (int fila = 0; fila < filas; fila++, y++) {
            for (int columna = 0; columna < porFila; columna++) {
                int octeto = siguiente();
                for (int bit = 0; bit < 8; bit++) {
                    if ((octeto & 0x80 >> bit) != 0) {
                        papel.setRGB(MARGEN + columna * 8 + bit, y, 0xFF000000);
                    }
                }
            }
        }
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
