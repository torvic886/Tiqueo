package com.tiqueo.soporte;

import java.util.List;
import java.util.Optional;

import com.tiqueo.configuracion.infra.RedLocal;

/** Red de mentira: las pruebas eligen la dirección del equipo. */
public class RedPrueba extends RedLocal {

    private volatile List<String> direcciones = List.of("192.168.1.50");

    public void fijar(String... nuevas) {
        direcciones = List.of(nuevas);
    }

    @Override
    public Optional<String> principal() {
        return direcciones.stream().findFirst();
    }

    @Override
    public List<String> direcciones() {
        return direcciones;
    }

    @Override
    public String equipo() {
        return "caja";
    }

    @Override
    public Firewall firewall() {
        return new Firewall(true, false);
    }
}
