package com.tiqueo.agente.impresora;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import com.tiqueo.agente.Trabajo;
import com.tiqueo.agente.boleta.VistaPrevia;

/**
 * Modo simulación: por cada boleta guarda los bytes que recibiría la impresora y una imagen dibujada a partir de
 * esos mismos bytes. Para simular fallos se escribe en {@code impresora.txt} (en la misma carpeta) el problema, por
 * ejemplo {@code La impresora no tiene papel.}; con {@code falla: ...} la impresora parece lista, pero cada boleta
 * falla al enviarla.
 */
public final class ImpresoraSimulada implements Impresora {

    private static final String FALLA = "falla:";

    private final Path carpeta;
    private final Path control;

    public ImpresoraSimulada(Path carpeta) throws IOException {
        this.carpeta = Files.createDirectories(carpeta);
        this.control = carpeta.resolve("impresora.txt");
    }

    @Override
    public boolean simulada() {
        return true;
    }

    @Override
    public List<String> disponibles() {
        return List.of();
    }

    @Override
    public String problema(String nombre) {
        String orden = orden();
        return orden.isEmpty() || orden.startsWith(FALLA) ? null : orden;
    }

    @Override
    public void imprimir(String nombre, Trabajo trabajo, byte[] boleta) throws FalloImpresion {
        String orden = orden();
        if (!orden.isEmpty()) {
            throw new FalloImpresion(orden.startsWith(FALLA) ? orden.substring(FALLA.length()).strip() : orden);
        }
        String archivo = trabajo.numero() + "-copia" + trabajo.copia() + "-trabajo" + trabajo.trabajoId();
        try {
            Files.write(carpeta.resolve(archivo + ".bin"), boleta);
            ImageIO.write(VistaPrevia.dibujar(boleta), "png", carpeta.resolve(archivo + ".png").toFile());
        } catch (IOException e) {
            throw new FalloImpresion("No se pudo guardar la boleta simulada.", e);
        }
    }

    private String orden() {
        try {
            return Files.exists(control) ? Files.readString(control).strip() : "";
        } catch (IOException e) {
            return "";
        }
    }
}
