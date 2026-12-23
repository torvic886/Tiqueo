package com.tiqueo.agente.boleta;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.tiqueo.agente.Ejemplos;
import com.tiqueo.agente.Trabajo;

class PlantillaTest {

    private static final int PUNTOS_POR_MM = 8;

    private final Plantilla plantilla = new Plantilla();

    /** El QR se lee en el papel dibujado con los mismos bytes que recibe la impresora. */
    @Test
    void laBoletaEsCortaYSuQrSeLee() throws Exception {
        BufferedImage papel = papel(Ejemplos.trabajo(1, "ORIGINAL", 1), null, "normal");
        assertEquals(Ejemplos.QR, leerQr(papel));
        assertTrue(papel.getHeight() <= 65 * PUNTOS_POR_MM, "Largo: " + papel.getHeight() / PUNTOS_POR_MM + " mm");
    }

    @Test
    void conTextosLargosNoSePierdeNadaNiSeTapaElQr() throws Exception {
        String nombre = "María Fernanda de los Ángeles Rodríguez-Santamaría Echeverría";
        String qr = "MARIA FERNANDA DE LOS ANGELES RODRIGUEZ CC 1098765432 TQ2.120.1234567.12.3.2V6K0QHT9ABM4RD7NE1UGS5CJP";
        Trabajo t = new Trabajo(1, "REIMPRESION", 12, "Supermercado y Distribuidora La Esperanza",
            "Gran Rifa de Aniversario y Navidad para todos los clientes del barrio 2026",
            "Bono de compra por quinientos mil pesos en electrodomésticos", "1234567", nombre, "1098765432",
            LocalDate.of(2027, 1, 30), Instant.parse("2026-12-19T19:32:10Z"),
            "Resolución 1234 de 2026 de la Lotería y Juegos del Departamento", "¡Gracias por participar! ".repeat(4),
            qr, null);
        assertEquals(qr, leerQr(papel(t, logo(96, 96), "larga")));
    }

    @Test
    void elLogoVaAlLadoDelNombreOEncimaSiEsAncho() throws Exception {
        Trabajo t = Ejemplos.trabajo(1, "ORIGINAL", 1);
        BufferedImage cuadrado = papel(t, logo(96, 96), "logo");
        BufferedImage ancho = papel(t, logo(576, 200), "logo-ancho");
        assertEquals(Ejemplos.QR, leerQr(cuadrado));
        assertEquals(Ejemplos.QR, leerQr(ancho));
        assertTrue(ancho.getHeight() > cuadrado.getHeight());
        // Un logo alto, de los que ya estaban guardados, se reduce a 12 mm.
        assertTrue(ancho.getHeight() <= 80 * PUNTOS_POR_MM);
    }

    @Test
    void laReimpresionYLaPruebaLlevanUnaFranjaNegra() throws Exception {
        int original = papel(Ejemplos.trabajo(1, "ORIGINAL", 1), null, "normal").getHeight();
        for (String tipo : List.of("REIMPRESION", "PRUEBA")) {
            BufferedImage papel = papel(Ejemplos.trabajo(1, tipo, 2), null, tipo.toLowerCase());
            assertEquals(original + 48, papel.getHeight());
            assertEquals(0xFF000000, papel.getRGB(VistaPrevia.MARGEN + 2, 20));
            assertEquals(Ejemplos.QR, leerQr(papel));
        }
    }

    @Test
    void empiezaReiniciandoLaImpresoraYTerminaCortando() {
        byte[] boleta = plantilla.armar(Ejemplos.trabajo(1, "ORIGINAL", 1), null);
        assertArrayEquals(new byte[] {0x1B, 0x40}, Arrays.copyOf(boleta, 2));
        assertArrayEquals(new byte[] {0x1D, 0x56, 66, 0},
            Arrays.copyOfRange(boleta, boleta.length - 4, boleta.length));
    }

    @Test
    void repartirNoParteLasPalabrasNiPierdeLetras() {
        FontMetrics medidas = new BufferedImage(1, 1, BufferedImage.TYPE_BYTE_GRAY).createGraphics()
            .getFontMetrics(new Font(Font.MONOSPACED, Font.PLAIN, 20));
        int letra = medidas.charWidth('A');
        assertEquals(List.of("Bono de compra por", "quinientos mil"),
            Plantilla.repartir("Bono de compra por quinientos mil", medidas, 20 * letra));
        assertEquals(List.of("AAAAA", "AA"), Plantilla.repartir("AAAAAAA", medidas, 5 * letra));
    }

    /** Dibuja el papel y lo deja en target/boletas para revisarlo a simple vista. */
    private BufferedImage papel(Trabajo t, BufferedImage logo, String nombre) throws IOException {
        BufferedImage papel = VistaPrevia.dibujar(plantilla.armar(t, logo));
        Path carpeta = Files.createDirectories(Path.of("target", "boletas"));
        ImageIO.write(papel, "png", carpeta.resolve(nombre + ".png").toFile());
        return papel;
    }

    private static BufferedImage logo(int ancho, int alto) {
        BufferedImage logo = new BufferedImage(ancho, alto, BufferedImage.TYPE_BYTE_BINARY);
        var g = logo.createGraphics();
        g.fillRect(0, 0, ancho, alto);
        g.setColor(java.awt.Color.BLACK);
        g.fillOval(4, 4, ancho - 8, alto - 8);
        g.dispose();
        return logo;
    }

    private static String leerQr(BufferedImage papel) throws ReaderException {
        int[] puntos = papel.getRGB(0, 0, papel.getWidth(), papel.getHeight(), null, 0, papel.getWidth());
        return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(
                new RGBLuminanceSource(papel.getWidth(), papel.getHeight(), puntos))),
            Map.of(DecodeHintType.TRY_HARDER, true)).getText();
    }
}
