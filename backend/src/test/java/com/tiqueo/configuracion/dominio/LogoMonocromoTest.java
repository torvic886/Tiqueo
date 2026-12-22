package com.tiqueo.configuracion.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.tiqueo.compartido.error.ErrorNegocio;

/** El logo queda como lo imprime el papel térmico (D-26). */
class LogoMonocromoTest {

    @Test
    void quedaEnBlancoYNegroYCabeEnElPapel() throws IOException {
        BufferedImage logo = abrir(LogoMonocromo.convertir(imagen("png", 2000, 500, new Color(47, 111, 237), true)));
        assertThat(logo.getWidth()).isEqualTo(576);
        assertThat(logo.getHeight()).isEqualTo(144);
        assertThat(logo.getColorModel().getPixelSize()).isEqualTo(1);
        // Lo transparente sale blanco (no negro) y el dibujo, negro.
        assertThat(logo.getRGB(2, 2)).isEqualTo(Color.WHITE.getRGB());
        assertThat(logo.getRGB(288, 72)).isEqualTo(Color.BLACK.getRGB());
    }

    @Test
    void unColorClaroTambienSeVeYUnaImagenPequenaNoSeAgranda() throws IOException {
        BufferedImage logo = abrir(LogoMonocromo.convertir(imagen("jpg", 120, 60, new Color(255, 214, 90), false)));
        assertThat(logo.getWidth()).isEqualTo(120);
        assertThat(logo.getRGB(60, 30)).isEqualTo(Color.BLACK.getRGB());
        assertThat(abrir(LogoMonocromo.convertir(imagen("png", 300, 900, Color.BLACK, false))).getHeight())
            .isEqualTo(200);
    }

    @Test
    void rechazaLoQueNoSirve() throws IOException {
        rechaza("%PDF-1.7 no es una imagen".getBytes(StandardCharsets.UTF_8), "no es una imagen PNG o JPG");
        rechaza(imagen("gif", 50, 50, Color.BLACK, false), "no es una imagen PNG o JPG");
        rechaza(imagen("png", 100, 100, Color.WHITE, false), "contraste");
        rechaza(new byte[LogoMonocromo.BYTES_MAXIMOS + 1], "2 MB");
        rechaza(new byte[0], "Elija una imagen");
        rechaza(imagen("png", 5001, 10, Color.BLACK, false), "5000");
        byte[] cortada = java.util.Arrays.copyOf(imagen("png", 400, 400, Color.BLUE, false), 60);
        rechaza(cortada, "No se pudo leer");
    }

    private static void rechaza(byte[] archivo, String mensaje) {
        assertThatThrownBy(() -> LogoMonocromo.convertir(archivo)).isInstanceOfSatisfying(ErrorNegocio.class,
            e -> assertThat(e.datos().toString()).contains(mensaje));
    }

    /** Un rectángulo del color dado en el centro, sobre fondo blanco o transparente. */
    private static byte[] imagen(String formato, int ancho, int alto, Color color, boolean transparente)
            throws IOException {
        BufferedImage imagen = new BufferedImage(ancho, alto,
            transparente ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = imagen.createGraphics();
        if (!transparente) {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, ancho, alto);
        }
        g.setColor(color);
        g.fillRect(ancho / 4, alto / 4, ancho / 2, alto / 2);
        g.dispose();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        assertThat(ImageIO.write(imagen, formato, salida)).isTrue();
        return salida.toByteArray();
    }

    private static BufferedImage abrir(byte[] png) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(png));
    }
}
