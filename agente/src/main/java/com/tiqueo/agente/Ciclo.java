package com.tiqueo.agente;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;

import com.tiqueo.agente.Diario.Entrada;
import com.tiqueo.agente.Diario.Momento;
import com.tiqueo.agente.Tiqueo.Latido;
import com.tiqueo.agente.boleta.Plantilla;
import com.tiqueo.agente.impresora.FalloImpresion;
import com.tiqueo.agente.impresora.Impresora;

/**
 * Trabajo continuo del agente (04_ARQUITECTURA §7): avisa que está vivo, toma una boleta, la imprime e informa.
 * De una en una: si la impresora falla, las siguientes esperan en Tiqueo y no se pierden.
 */
final class Ciclo {

    static final Duration ENTRE_LATIDOS = Duration.ofSeconds(5);
    private static final Logger LOG = Logger.getLogger(Ciclo.class.getName());
    private static final String DUDA = "El agente se detuvo mientras imprimía esta boleta. Revise si el papel salió.";

    private final Tiqueo tiqueo;
    private final Impresora impresora;
    private final Plantilla plantilla;
    private final Diario diario;
    private final Clock clock;
    private final String version;

    private Instant ultimoLatido = Instant.MIN;
    private String elegida = "";
    private String problema;
    private Long versionLogo;
    private BufferedImage logo;

    Ciclo(Tiqueo tiqueo, Impresora impresora, Plantilla plantilla, Diario diario, Clock clock, String version) {
        this.tiqueo = tiqueo;
        this.impresora = impresora;
        this.plantilla = plantilla;
        this.diario = diario;
        this.clock = clock;
        this.version = version;
    }

    /** Un paso. {@code true} si imprimió o informó algo: conviene seguir sin esperar. */
    boolean paso() throws IOException, InterruptedException {
        latir();
        // Primero se aclara la boleta anterior: mientras tanto no se imprime nada más.
        Optional<Entrada> anterior = diario.pendiente();
        if (anterior.isPresent()) {
            Entrada e = anterior.get();
            tiqueo.resultado(e.trabajoId(), e.momento() == Momento.IMPRESO ? null : DUDA);
            diario.cerrar();
            return true;
        }
        if (!lista()) {
            return false;
        }
        Optional<Trabajo> trabajo = tiqueo.tomar();
        if (trabajo.isEmpty()) {
            return false;
        }
        imprimir(trabajo.get());
        return true;
    }

    private void imprimir(Trabajo t) throws IOException, InterruptedException {
        try {
            byte[] boleta = plantilla.armar(t, logo(t.logoVersion()));
            diario.anotar(t.trabajoId(), Momento.IMPRIMIENDO);
            impresora.imprimir(elegida, t, boleta);
            diario.anotar(t.trabajoId(), Momento.IMPRESO);
            LOG.info(() -> "Trabajo " + t.trabajoId() + ": boleta " + t.numero() + " enviada");
        } catch (FalloImpresion | RuntimeException e) {
            LOG.log(Level.WARNING, "Trabajo " + t.trabajoId() + ": no se imprimió", e);
            diario.cerrar();
            tiqueo.resultado(t.trabajoId(), e instanceof FalloImpresion ? e.getMessage()
                : "No se pudo armar la boleta. Avise al administrador.");
            return;
        }
        tiqueo.resultado(t.trabajoId(), null);
        diario.cerrar();
    }

    private void latir() throws IOException, InterruptedException {
        Instant ahora = clock.instant();
        String actual = estado();
        // Un cambio en la impresora se avisa enseguida.
        if (ultimoLatido.plus(ENTRE_LATIDOS).isAfter(ahora) && Objects.equals(actual, problema)) {
            return;
        }
        avisar(actual, ahora);
        // Al arrancar se conoce la impresora elegida con la primera respuesta: su estado se avisa sin esperar.
        String conImpresora = estado();
        if (!Objects.equals(conImpresora, problema)) {
            avisar(conImpresora, ahora);
        }
    }

    private void avisar(String estado, Instant ahora) throws IOException, InterruptedException {
        elegida = tiqueo.latido(new Latido(version, impresora.simulada(), impresora.disponibles(), estado));
        problema = estado;
        ultimoLatido = ahora;
    }

    private String estado() {
        return elegida.isEmpty() && !impresora.simulada() ? null : impresora.problema(elegida);
    }

    private boolean lista() {
        return problema == null && (impresora.simulada() || !elegida.isEmpty());
    }

    private BufferedImage logo(Long versionPedida) throws IOException, InterruptedException {
        if (!Objects.equals(versionPedida, versionLogo)) {
            Optional<byte[]> png = versionPedida == null ? Optional.empty() : tiqueo.logo();
            logo = png.isEmpty() ? null : ImageIO.read(new ByteArrayInputStream(png.get()));
            versionLogo = versionPedida;
        }
        return logo;
    }
}
