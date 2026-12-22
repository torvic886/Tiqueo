package com.tiqueo.agente;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/** Lo que el agente le pide a Tiqueo. */
interface Tiqueo {

    record Latido(String version, boolean simulacion, List<String> impresoras, String problema) {
    }

    /** Envía el estado y devuelve el nombre de la impresora elegida (vacío si falta elegirla). */
    String latido(Latido latido) throws IOException, InterruptedException;

    /** La siguiente boleta de la cola. */
    Optional<Trabajo> tomar() throws IOException, InterruptedException;

    /** @param error {@code null} si se imprimió */
    void resultado(long trabajoId, String error) throws IOException, InterruptedException;

    /** Logo en PNG; vacío si no hay. */
    Optional<byte[]> logo() throws IOException, InterruptedException;
}
