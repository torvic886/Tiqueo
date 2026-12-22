package com.tiqueo.agente.boleta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.tiqueo.agente.Ejemplos;

class PlantillaTest {

    private static final Charset CP850 = Charset.forName("IBM850");

    /** El QR se lee en la imagen dibujada con los mismos bytes que recibe la impresora. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void elQrDeLaBoletaSeLee(boolean comoImagen) throws Exception {
        BufferedImage papel = VistaPrevia.dibujar(
            new Plantilla(comoImagen).armar(Ejemplos.trabajo(1, "ORIGINAL", 1), null));
        int[] puntos = new int[papel.getWidth() * papel.getHeight()];
        for (int y = 0; y < papel.getHeight(); y++) {
            for (int x = 0; x < papel.getWidth(); x++) {
                puntos[y * papel.getWidth() + x] = papel.getRGB(x, y);
            }
        }
        String leido = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(
                new RGBLuminanceSource(papel.getWidth(), papel.getHeight(), puntos))),
            Map.of(DecodeHintType.TRY_HARDER, true)).getText();
        assertEquals(Ejemplos.QR, leido);
    }

    @Test
    void conservaTildesYTerminaCortando() {
        byte[] boleta = new Plantilla(false).armar(Ejemplos.trabajo(1, "ORIGINAL", 1), null);
        String texto = new String(boleta, CP850);
        assertTrue(texto.contains("José Muñoz Peña"));
        assertTrue(texto.contains("NÚMERO"));
        assertTrue(texto.contains("Fecha del sorteo: 30/01/2027"));
        assertTrue(texto.contains("Entregada: 19/12/2026 14:32"));
        assertFalse(texto.contains("REIMPRESIÓN"));
        // Inicia limpiando la impresora, sin modo chino y con la página 850; termina con el corte.
        assertEquals(List.of(0x1B, 0x40, 0x1C, 0x2E, 0x1B, 0x74, 2), enteros(Arrays.copyOf(boleta, 7)));
        assertEquals(List.of(0x1D, 0x56, 66, 0), enteros(Arrays.copyOfRange(boleta, boleta.length - 4, boleta.length)));
    }

    @Test
    void laReimpresionLlevaSuMarcaYLaPruebaDiceQueNoParticipa() {
        assertTrue(new String(new Plantilla(false).armar(Ejemplos.trabajo(1, "REIMPRESION", 2), null), CP850)
            .contains("REIMPRESIÓN n.º 2"));
        assertTrue(new String(new Plantilla(false).armar(Ejemplos.trabajo(1, "PRUEBA", 1), null), CP850)
            .contains("no participa"));
    }

    @Test
    void losTextosLargosSeRepartenSinPartirPalabras() {
        assertEquals(List.of("Bono de compra por", "quinientos mil"), EscPos.repartir("Bono de compra por quinientos mil", 20));
        assertEquals(List.of("AAAAA", "AA"), EscPos.repartir("AAAAAAA", 5));
    }

    @Test
    void loQueLaImpresoraNoTieneSeReemplaza() {
        String texto = new String(new EscPos().texto("“Bono” – año… Łódź 🎁").cortar(), CP850);
        assertTrue(texto.contains("\"Bono\" - año... ?ódz ?"), texto);
    }

    @Test
    void elLogoCabeEnElPapel() {
        BufferedImage logo = new BufferedImage(576, 200, BufferedImage.TYPE_BYTE_BINARY);
        BufferedImage papel = VistaPrevia.dibujar(new Plantilla(false).armar(Ejemplos.trabajo(1, "ORIGINAL", 1), logo));
        assertEquals(0xFF000000, papel.getRGB(papel.getWidth() / 2, 100));
    }

    private static List<Integer> enteros(byte[] bytes) {
        return java.util.stream.IntStream.range(0, bytes.length).mapToObj(i -> bytes[i] & 0xFF).toList();
    }
}
