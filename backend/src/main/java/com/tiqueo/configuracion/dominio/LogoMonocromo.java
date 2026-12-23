package com.tiqueo.configuracion.dominio;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;

import javax.imageio.ImageIO;

import com.tiqueo.compartido.ImagenSubida;
import com.tiqueo.compartido.error.ErrorNegocio;

/**
 * Convierte el logo a blanco y negro puro, como lo imprime el papel térmico (D-26): fondo blanco en lugar de
 * transparencia, 576 puntos de ancho como máximo y un umbral calculado para cada imagen (método de Otsu), de modo
 * que los colores claros sobre fondo blanco también se vean.
 */
public final class LogoMonocromo {

    public static final int ANCHO_MAXIMO = 576;
    /** 25 mm de papel: más alto gastaría papel en cada boleta. */
    public static final int ALTO_MAXIMO = 200;
    private static final int MEGAS_MAXIMOS = 2;

    private LogoMonocromo() {
    }

    /** Devuelve un PNG de 1 bit por punto. */
    public static byte[] convertir(byte[] archivo) {
        int[][] grises = grises(ImagenSubida.leer(archivo, MEGAS_MAXIMOS, "logo"));
        int umbral = umbral(grises);
        int alto = grises.length;
        int ancho = grises[0].length;
        BufferedImage salida = new BufferedImage(ancho, alto, BufferedImage.TYPE_BYTE_BINARY);
        for (int y = 0; y < alto; y++) {
            for (int x = 0; x < ancho; x++) {
                salida.setRGB(x, y, grises[y][x] <= umbral ? 0xFF000000 : 0xFFFFFFFF);
            }
        }
        try {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(salida, "png", png);
            return png.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar el logo", e);
        }
    }

    private static int[][] grises(BufferedImage original) {
        BufferedImage imagen = ImagenSubida.reducir(original, ANCHO_MAXIMO, ALTO_MAXIMO);
        int ancho = imagen.getWidth();
        int alto = imagen.getHeight();
        int[][] grises = new int[alto][ancho];
        for (int y = 0; y < alto; y++) {
            for (int x = 0; x < ancho; x++) {
                Color c = new Color(imagen.getRGB(x, y));
                grises[y][x] = (int) Math.round(0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue());
            }
        }
        return grises;
    }

    /** Otsu: el nivel de gris que mejor separa el dibujo del fondo. */
    private static int umbral(int[][] grises) {
        int[] histograma = new int[256];
        int minimo = 255;
        int maximo = 0;
        long suma = 0;
        for (int[] fila : grises) {
            for (int gris : fila) {
                histograma[gris]++;
                suma += gris;
                minimo = Math.min(minimo, gris);
                maximo = Math.max(maximo, gris);
            }
        }
        if (maximo - minimo < 32) {
            throw error("La imagen casi no tiene contraste y saldría vacía o toda negra. Use una con fondo claro y "
                + "dibujo oscuro.");
        }
        long total = (long) grises.length * grises[0].length;
        long pesoOscuro = 0;
        long sumaOscuro = 0;
        double mejor = -1;
        int umbral = 127;
        for (int nivel = 0; nivel < 255; nivel++) {
            pesoOscuro += histograma[nivel];
            sumaOscuro += (long) nivel * histograma[nivel];
            long pesoClaro = total - pesoOscuro;
            if (pesoOscuro == 0 || pesoClaro == 0) {
                continue;
            }
            double diferencia = (double) sumaOscuro / pesoOscuro - (double) (suma - sumaOscuro) / pesoClaro;
            double separacion = pesoOscuro * (double) pesoClaro * diferencia * diferencia;
            if (separacion > mejor) {
                mejor = separacion;
                umbral = nivel;
            }
        }
        return umbral;
    }

    private static ErrorNegocio error(String mensaje) {
        return ErrorNegocio.validacion(Map.of("logo", mensaje));
    }
}
