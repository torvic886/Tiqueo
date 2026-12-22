package com.tiqueo.soporte;

import java.nio.file.Path;
import java.util.List;

import com.tiqueo.configuracion.infra.UnidadesExtraibles;

/** Memoria USB simulada con una carpeta. */
public class UsbPrueba extends UnidadesExtraibles {

    private List<Unidad> unidades = List.of();

    public void conectar(Path carpeta, long libre) {
        unidades = List.of(new Unidad(carpeta.toString(), "USB de prueba", libre));
    }

    public void desconectar() {
        unidades = List.of();
    }

    @Override
    public List<Unidad> conectadas() {
        return unidades;
    }
}
