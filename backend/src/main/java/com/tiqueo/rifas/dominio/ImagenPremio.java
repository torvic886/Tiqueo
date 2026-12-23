package com.tiqueo.rifas.dominio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import com.tiqueo.compartido.ImagenSubida;

/**
 * Imagen de un premio, solo para pantalla (RF-RIF-02). Se guarda reducida y siempre como JPG: ocupa poco en los
 * respaldos y pierde los datos ocultos de la foto, como el lugar donde se tomó.
 */
public final class ImagenPremio {

    public static final int LADO_MAXIMO = 800;
    private static final int MEGAS_MAXIMOS = 1;

    private ImagenPremio() {
    }

    public static byte[] convertir(byte[] archivo) {
        try {
            ByteArrayOutputStream jpg = new ByteArrayOutputStream();
            ImageIO.write(ImagenSubida.reducir(ImagenSubida.leer(archivo, MEGAS_MAXIMOS, "imagen"), LADO_MAXIMO,
                LADO_MAXIMO), "jpg", jpg);
            return jpg.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar la imagen del premio", e);
        }
    }
}
