package com.tiqueo.agente;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.util.Optional;
import java.util.logging.FileHandler;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import com.tiqueo.agente.boleta.Plantilla;
import com.tiqueo.agente.impresora.Impresora;
import com.tiqueo.agente.impresora.ImpresoraSimulada;
import com.tiqueo.agente.impresora.ImpresoraWindows;

/**
 * Agente de impresión de Tiqueo (04_ARQUITECTURA §7). Corre en el equipo que tiene la impresora.
 * Uso: {@code java -jar tiqueo-agente.jar [--config agente.properties] [--simular carpeta]}.
 */
public final class AgenteApp {

    private static final Logger LOG = Logger.getLogger("com.tiqueo.agente");
    private static final long PAUSA_MS = 1000;
    private static final long PAUSA_SIN_CONEXION_MS = 3000;
    private static final int BYTES_REGISTRO = 2_000_000;
    private static final int REGISTROS = 5;

    private AgenteApp() {
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        System.setProperty("java.awt.headless", "true");
        System.setProperty("java.util.logging.SimpleFormatter.format", "%1$tF %1$tT %4$s %5$s%6$s%n");
        Ajustes ajustes = Ajustes.leer(args);
        Path datos = Files.createDirectories(ajustes.datos());
        registrarEn(datos);
        // Dos agentes a la vez compartirían el diario: solo se permite uno.
        try (FileChannel canal = FileChannel.open(datos.resolve("agente.lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE);
             FileLock unico = canal.tryLock()) {
            if (unico == null) {
                LOG.severe("Ya hay un agente de impresión funcionando en este equipo.");
                System.exit(1);
            }
            trabajar(ajustes, datos);
        }
    }

    private static void trabajar(Ajustes ajustes, Path datos) throws IOException, InterruptedException {
        Impresora impresora = ajustes.simulacion() == null ? new ImpresoraWindows()
            : new ImpresoraSimulada(ajustes.simulacion());
        String version = Optional.ofNullable(AgenteApp.class.getPackage().getImplementationVersion())
            .orElse("desarrollo");
        Ciclo ciclo = new Ciclo(new ClienteTiqueo(ajustes.url(), ajustes.token()), impresora,
            new Plantilla(ajustes.qrComoImagen()), new Diario(datos), Clock.systemUTC(), version);
        LOG.info(() -> "Agente " + version + " listo para " + ajustes.url()
            + (impresora.simulada() ? " en modo simulación: " + ajustes.simulacion().toAbsolutePath() : ""));
        String avisado = null;
        while (true) {
            try {
                boolean siguio = ciclo.paso();
                if (avisado != null) {
                    LOG.info("Conexión con Tiqueo recuperada");
                    avisado = null;
                }
                if (!siguio) {
                    Thread.sleep(PAUSA_MS);
                }
            } catch (IOException | RuntimeException e) {
                // Un aviso por problema, no uno cada tres segundos.
                String motivo = e.toString();
                if (!motivo.equals(avisado)) {
                    LOG.warning("Sin conexión con Tiqueo: " + motivo);
                    avisado = motivo;
                }
                Thread.sleep(PAUSA_SIN_CONEXION_MS);
            }
        }
    }

    private static void registrarEn(Path datos) throws IOException {
        FileHandler archivo = new FileHandler(datos.resolve("agente-%g.log").toString().replace('\\', '/'),
            BYTES_REGISTRO, REGISTROS, true);
        archivo.setFormatter(new SimpleFormatter());
        archivo.setEncoding("UTF-8");
        LOG.addHandler(archivo);
    }
}
