package com.tiqueo.configuracion.dominio;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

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
    public static final int BYTES_MAXIMOS = 2 * 1024 * 1024;
    private static final int LADO_MAXIMO = 5000;

    private LogoMonocromo() {
    }

    /** Devuelve un PNG de 1 bit por punto. */
    public static byte[] convertir(byte[] archivo) {
        if (archivo == null || archivo.length == 0) {
            throw error("Elija una imagen PNG o JPG.");
        }
        if (archivo.length > BYTES_MAXIMOS) {
            throw error("La imagen supera el máximo de 2 MB.");
        }
        int[][] grises = grises(leer(archivo));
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

    private static BufferedImage leer(byte[] archivo) {
        try (ImageInputStream entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(archivo))) {
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(entrada);
            if (!lectores.hasNext()) {
                throw error("El archivo no es una imagen PNG o JPG.");
            }
            ImageReader lector = lectores.next();
            try {
                String formato = lector.getFormatName().toLowerCase(Locale.ROOT);
                if (!formato.equals("png") && !formato.equals("jpeg")) {
                    throw error("El archivo no es una imagen PNG o JPG.");
                }
                lector.setInput(entrada);
                // Se miran las medidas antes de abrirla: una imagen pequeña en disco puede ocupar mucha memoria.
                if (lector.getWidth(0) > LADO_MAXIMO || lector.getHeight(0) > LADO_MAXIMO) {
                    throw error("La imagen es demasiado grande: el máximo es de 5000 × 5000 puntos.");
                }
                return lector.read(0);
            } finally {
                lector.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ErrorNegocio negocio) {
                throw negocio;
            }
            throw error("No se pudo leer la imagen. Guárdela de nuevo como PNG y vuelva a intentarlo.");
        }
    }

    private static int[][] grises(BufferedImage original) {
        double escala = Math.min(1, Math.min((double) ANCHO_MAXIMO / original.getWidth(),
            (double) ALTO_MAXIMO / original.getHeight()));
        int ancho = Math.max(1, (int) Math.round(original.getWidth() * escala));
        int alto = Math.max(1, (int) Math.round(original.getHeight() * escala));
        BufferedImage imagen = sobreBlanco(original, original.getWidth(), original.getHeight());
        // Reducir a la mitad varias veces conserva los trazos finos mejor que un solo salto grande.
        while (imagen.getWidth() / 2 >= ancho && imagen.getHeight() / 2 >= alto) {
            imagen = sobreBlanco(imagen, imagen.getWidth() / 2, imagen.getHeight() / 2);
        }
        imagen = sobreBlanco(imagen, ancho, alto);
        int[][] grises = new int[alto][ancho];
        for (int y = 0; y < alto; y++) {
            for (int x = 0; x < ancho; x++) {
                Color c = new Color(imagen.getRGB(x, y));
                grises[y][x] = (int) Math.round(0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue());
            }
        }
        return grises;
    }

    private static BufferedImage sobreBlanco(BufferedImage imagen, int ancho, int alto) {
        BufferedImage lienzo = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = lienzo.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, ancho, alto);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(imagen, 0, 0, ancho, alto, null);
        g.dispose();
        return lienzo;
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
