package com.tiqueo.agente.boleta;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

/** Arma los comandos ESC/POS de una boleta de 80 mm: 576 puntos de ancho, 48 letras por línea. */
final class EscPos {

    static final int PUNTOS = 576;
    static final int COLUMNAS = 48;
    static final int ALTO_LETRA = 24;
    /** Página de códigos 850: tiene todas las tildes del español, también en mayúscula. */
    static final Charset LETRAS = Charset.forName("IBM850");
    private static final int PAGINA_850 = 2;

    private static final int ESC = 0x1B;
    private static final int GS = 0x1D;
    private static final int FS = 0x1C;

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream(4096);
    private final CharsetEncoder codificador = LETRAS.newEncoder();

    EscPos iniciar() {
        poner(ESC, '@');
        poner(FS, '.'); // Sin modo chino: si no, dos letras con tilde seguidas salen como un ideograma.
        poner(ESC, 't', PAGINA_850);
        poner(ESC, 'a', 1); // Centrado
        return this;
    }

    /** Texto centrado, repartido en las líneas que hagan falta sin partir palabras. */
    EscPos texto(String texto, int ancho, int alto, boolean negrita) {
        poner(ESC, 'E', negrita ? 1 : 0);
        poner(GS, '!', (ancho - 1) << 4 | (alto - 1));
        for (String linea : repartir(imprimible(texto), COLUMNAS / ancho)) {
            bytes.writeBytes(linea.getBytes(LETRAS));
            poner('\n');
        }
        return this;
    }

    EscPos texto(String texto) {
        return texto(texto, 1, 1, false);
    }

    /** Letras blancas sobre fondo negro. */
    EscPos destacado(String texto) {
        poner(GS, 'B', 1);
        texto(" " + texto + " ", 2, 2, true);
        poner(GS, 'B', 0);
        return this;
    }

    EscPos linea() {
        return texto("-".repeat(COLUMNAS));
    }

    EscPos avanzar(int lineas) {
        poner(ESC, 'd', lineas);
        return this;
    }

    /** Imagen en blanco y negro; lo oscuro se imprime. */
    EscPos imagen(BufferedImage imagen) {
        int ancho = Math.min(imagen.getWidth(), PUNTOS);
        int porFila = (ancho + 7) / 8;
        int alto = imagen.getHeight();
        poner(GS, 'v', '0', 0, porFila & 0xFF, porFila >> 8, alto & 0xFF, alto >> 8);
        for (int y = 0; y < alto; y++) {
            for (int i = 0; i < porFila; i++) {
                int octeto = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int x = i * 8 + bit;
                    if (x < ancho && (imagen.getRGB(x, y) & 0xFF) < 128) {
                        octeto |= 0x80 >> bit;
                    }
                }
                poner(octeto);
            }
        }
        return this;
    }

    /** QR dibujado por la impresora, con corrección de errores media. */
    EscPos qrNativo(String contenido, int puntosPorModulo) {
        byte[] datos = contenido.getBytes(StandardCharsets.US_ASCII);
        int largo = datos.length + 3;
        poner(GS, '(', 'k', 4, 0, 49, 65, 50, 0);
        poner(GS, '(', 'k', 3, 0, 49, 67, puntosPorModulo);
        poner(GS, '(', 'k', 3, 0, 49, 69, 49);
        poner(GS, '(', 'k', largo & 0xFF, largo >> 8, 49, 80, 48);
        bytes.writeBytes(datos);
        poner(GS, '(', 'k', 3, 0, 49, 81, 48);
        return this;
    }

    /** El mismo QR enviado como imagen, para impresoras que no lo dibujan bien. */
    EscPos qrImagen(String contenido, int puntosPorModulo) {
        return imagen(dibujarQr(contenido, puntosPorModulo));
    }

    static BufferedImage dibujarQr(String contenido, int puntosPorModulo) {
        try {
            BitMatrix matriz = new QRCodeWriter().encode(contenido, BarcodeFormat.QR_CODE, 0, 0,
                Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 0));
            int lado = matriz.getWidth() * puntosPorModulo;
            BufferedImage imagen = new BufferedImage(lado, lado, BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < lado; y++) {
                for (int x = 0; x < lado; x++) {
                    imagen.setRGB(x, y, matriz.get(x / puntosPorModulo, y / puntosPorModulo) ? 0 : 0xFFFFFF);
                }
            }
            return imagen;
        } catch (WriterException e) {
            throw new IllegalArgumentException("El QR no se pudo dibujar", e);
        }
    }

    /** Avanza el papel hasta la cuchilla y corta. */
    byte[] cortar() {
        poner(GS, 'V', 66, 0);
        return bytes.toByteArray();
    }

    private void poner(int... valores) {
        for (int valor : valores) {
            bytes.write(valor);
        }
    }

    /** Cambia lo que la impresora no tiene por su equivalente más cercano. */
    private String imprimible(String texto) {
        String limpio = Normalizer.normalize(texto, Normalizer.Form.NFC)
            .replaceAll("[“”„]", "\"").replaceAll("[‘’]", "'").replaceAll("[–—]", "-").replace("…", "...")
            .replaceAll("[\\p{Cntrl}\\s]+", " ");
        StringBuilder salida = new StringBuilder();
        limpio.codePoints().forEach(c -> {
            String letra = Character.toString(c);
            if (codificador.canEncode(letra)) {
                salida.append(letra);
            } else {
                String base = Normalizer.normalize(letra, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
                salida.append(!base.isEmpty() && codificador.canEncode(base) ? base : "?");
            }
        });
        return salida.toString();
    }

    static List<String> repartir(String texto, int columnas) {
        List<String> lineas = new ArrayList<>();
        String resto = texto;
        while (resto.length() > columnas) {
            int corte = resto.lastIndexOf(' ', columnas);
            if (corte <= 0) {
                corte = columnas;
            }
            lineas.add(resto.substring(0, corte));
            resto = resto.substring(corte).stripLeading();
        }
        lineas.add(resto);
        return lineas;
    }
}
