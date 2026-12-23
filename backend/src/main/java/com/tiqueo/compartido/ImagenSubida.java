package com.tiqueo.compartido;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import com.tiqueo.compartido.error.ErrorNegocio;

/**
 * Lectura segura de una imagen que sube el usuario: comprueba el tamaño, el formato real (no la extensión) y las
 * medidas antes de abrirla. Los errores se asocian al campo del formulario.
 */
public final class ImagenSubida {

    private static final int LADO_MAXIMO = 5000;

    private ImagenSubida() {
    }

    public static BufferedImage leer(byte[] archivo, int megasMaximos, String campo) {
        if (archivo == null || archivo.length == 0) {
            throw error(campo, "Elija una imagen PNG o JPG.");
        }
        if (archivo.length > megasMaximos * 1024 * 1024) {
            throw error(campo, "La imagen supera el máximo de " + megasMaximos + " MB.");
        }
        try (ImageInputStream entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(archivo))) {
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(entrada);
            if (!lectores.hasNext()) {
                throw error(campo, "El archivo no es una imagen PNG o JPG.");
            }
            ImageReader lector = lectores.next();
            try {
                String formato = lector.getFormatName().toLowerCase(Locale.ROOT);
                if (!formato.equals("png") && !formato.equals("jpeg")) {
                    throw error(campo, "El archivo no es una imagen PNG o JPG.");
                }
                lector.setInput(entrada);
                // Se miran las medidas antes de abrirla: una imagen pequeña en disco puede ocupar mucha memoria.
                if (lector.getWidth(0) > LADO_MAXIMO || lector.getHeight(0) > LADO_MAXIMO) {
                    throw error(campo, "La imagen es demasiado grande: el máximo es de 5000 × 5000 puntos.");
                }
                return lector.read(0);
            } finally {
                lector.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ErrorNegocio negocio) {
                throw negocio;
            }
            throw error(campo, "No se pudo leer la imagen. Guárdela de nuevo como PNG y vuelva a intentarlo.");
        }
    }

    /**
     * Reduce la imagen, sin agrandarla ni deformarla, hasta que quepa en las medidas dadas. Queda sobre fondo blanco
     * en lugar de transparente.
     */
    public static BufferedImage reducir(BufferedImage original, int anchoMaximo, int altoMaximo) {
        double escala = Math.min(1, Math.min((double) anchoMaximo / original.getWidth(),
            (double) altoMaximo / original.getHeight()));
        int ancho = Math.max(1, (int) Math.round(original.getWidth() * escala));
        int alto = Math.max(1, (int) Math.round(original.getHeight() * escala));
        BufferedImage imagen = sobreBlanco(original, original.getWidth(), original.getHeight());
        // Reducir a la mitad varias veces conserva los trazos finos mejor que un solo salto grande.
        while (imagen.getWidth() / 2 >= ancho && imagen.getHeight() / 2 >= alto) {
            imagen = sobreBlanco(imagen, imagen.getWidth() / 2, imagen.getHeight() / 2);
        }
        return sobreBlanco(imagen, ancho, alto);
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

    private static ErrorNegocio error(String campo, String mensaje) {
        return ErrorNegocio.validacion(Map.of(campo, mensaje));
    }
}
