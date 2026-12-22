package com.tiqueo.agente;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Ajustes del agente. Se leen de un archivo {@code agente.properties}.
 *
 * @param url          dirección de Tiqueo ({@code url})
 * @param token        archivo con el token que crea Tiqueo ({@code token})
 * @param datos        carpeta del diario y de los registros ({@code datos})
 * @param qrComoImagen {@code qr=imagen} si la impresora no dibuja bien el QR; {@code qr=nativo} por defecto
 * @param simulacion   carpeta de boletas simuladas ({@code --simular}); {@code null} para imprimir de verdad
 */
record Ajustes(String url, Path token, Path datos, boolean qrComoImagen, Path simulacion) {

    private static final Path PREDETERMINADO = Path.of("C:/ProgramData/Tiqueo/config/agente.properties");

    static Ajustes leer(String[] argumentos) throws IOException {
        Path archivo = PREDETERMINADO;
        Path simulacion = null;
        for (int i = 0; i < argumentos.length; i += 2) {
            if (i + 1 == argumentos.length) {
                throw new IllegalArgumentException("Falta el valor de " + argumentos[i]);
            }
            switch (argumentos[i]) {
                case "--config" -> archivo = Path.of(argumentos[i + 1]);
                case "--simular" -> simulacion = Path.of(argumentos[i + 1]);
                default -> throw new IllegalArgumentException("Opción desconocida: " + argumentos[i]);
            }
        }
        Properties p = new Properties();
        if (Files.exists(archivo)) {
            try (Reader lector = Files.newBufferedReader(archivo)) {
                p.load(lector);
            }
        }
        return new Ajustes(p.getProperty("url", "http://localhost:8080"),
            Path.of(p.getProperty("token", "C:/ProgramData/Tiqueo/config/agente.token")),
            Path.of(p.getProperty("datos", "C:/ProgramData/Tiqueo/agente")),
            "imagen".equals(p.getProperty("qr")), simulacion);
    }
}
