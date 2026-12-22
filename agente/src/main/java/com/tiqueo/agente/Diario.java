package com.tiqueo.agente;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

/**
 * Recuerda en disco la boleta en curso, para no imprimirla dos veces si el agente se detiene (C-09): dos papeles con
 * el mismo número en la urna darían ventaja a un participante.
 */
final class Diario {

    enum Momento {
        /** Se iba a enviar a la impresora; si el agente se detuvo aquí, no se sabe si salió. */
        IMPRIMIENDO,
        /** Ya se envió; falta avisar a Tiqueo. */
        IMPRESO
    }

    record Entrada(long trabajoId, Momento momento) {
    }

    private final Path archivo;

    Diario(Path carpeta) throws IOException {
        this.archivo = Files.createDirectories(carpeta).resolve("diario.txt");
    }

    Optional<Entrada> pendiente() throws IOException {
        if (!Files.exists(archivo)) {
            return Optional.empty();
        }
        String[] partes = Files.readString(archivo).strip().split(" ");
        return Optional.of(new Entrada(Long.parseLong(partes[0]), Momento.valueOf(partes[1])));
    }

    /** Queda en el disco, no solo en la memoria de Windows, antes de continuar. */
    void anotar(long trabajoId, Momento momento) throws IOException {
        Path parcial = archivo.resolveSibling("diario.parcial");
        Files.write(parcial, (trabajoId + " " + momento).getBytes(StandardCharsets.US_ASCII),
            StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE,
            StandardOpenOption.SYNC);
        Files.move(parcial, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    void cerrar() throws IOException {
        Files.deleteIfExists(archivo);
    }
}
