package com.tiqueo.configuracion.infra;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

/** Memorias USB conectadas a este equipo (RF-CFG-03). */
@Component
public class UnidadesExtraibles {

    /** @param ruta raíz de la unidad, por ejemplo {@code E:\} */
    public record Unidad(String ruta, String nombre, long libre) {
    }

    public List<Unidad> conectadas() {
        List<Unidad> unidades = new ArrayList<>();
        for (Path raiz : FileSystems.getDefault().getRootDirectories()) {
            try {
                FileStore disco = Files.getFileStore(raiz);
                // Atributo propio de Windows; en otros sistemas no existe y no se ofrece ninguna unidad.
                if (Boolean.TRUE.equals(disco.getAttribute("volume:isRemovable")) && !disco.isReadOnly()) {
                    unidades.add(new Unidad(raiz.toString(), disco.name(), disco.getUsableSpace()));
                }
            } catch (IOException | UnsupportedOperationException e) {
                // Lector de tarjetas vacío o unidad sin acceso: no se ofrece.
                continue;
            }
        }
        return unidades;
    }
}
