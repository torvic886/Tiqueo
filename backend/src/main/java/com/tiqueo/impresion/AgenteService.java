package com.tiqueo.impresion;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.ArchivoPrivado;
import com.tiqueo.compartido.DatosRestaurados;
import com.tiqueo.configuracion.Ajustes;
import com.tiqueo.configuracion.ConfiguracionService;
import com.tiqueo.firma.FirmaService;
import com.tiqueo.firma.dominio.CodigoQr;
import com.tiqueo.impresion.config.ImpresionProperties;
import com.tiqueo.impresion.dominio.TrabajoAgente;
import com.tiqueo.impresion.infra.EstacionJdbc;
import com.tiqueo.impresion.infra.EstacionJdbc.Estacion;
import com.tiqueo.impresion.infra.TrabajosJdbc;
import com.tiqueo.impresion.infra.TrabajosJdbc.DatosImpresion;

/**
 * Atiende al agente de impresión (RF-PRN-02, 04_ARQUITECTURA §7): lo identifica por su token, le entrega trabajos,
 * recibe los resultados y recuerda su último contacto. El archivo del token manda: si la base de datos tiene otro
 * (por ejemplo, tras restaurar un respaldo), se corrige sola.
 */
@Service
public class AgenteService {

    private static final Logger LOG = LoggerFactory.getLogger(AgenteService.class);
    private static final int MAXIMO_LOTE = 10;
    private static final int MAXIMO_ERROR = 500;

    private final TrabajosJdbc trabajos;
    private final EstacionJdbc estaciones;
    private final FirmaService firma;
    private final ConfiguracionService configuracion;
    private final ImpresionProperties propiedades;
    private final Clock clock;

    private volatile Contacto ultimo;
    private volatile String impresoraElegida = "";

    AgenteService(TrabajosJdbc trabajos, EstacionJdbc estaciones, FirmaService firma,
                  ConfiguracionService configuracion, ImpresionProperties propiedades, Clock clock) {
        this.trabajos = trabajos;
        this.estaciones = estaciones;
        this.firma = firma;
        this.configuracion = configuracion;
        this.propiedades = propiedades;
        this.clock = clock;
    }

    /** Estado que informa el agente. {@code problema} es nulo si la impresora está lista. */
    public record Latido(String version, boolean simulacion, List<String> impresoras, String problema) {
    }

    /** Respuesta al latido: con qué impresora trabajar. */
    public record Instrucciones(String impresora) {
    }

    record Contacto(Latido latido, Instant en) {
    }

    // ───────────── identidad ─────────────

    @EventListener(ApplicationReadyEvent.class)
    void alArrancar() {
        asegurarEstacion();
        impresoraElegida = estaciones.local().map(Estacion::impresora).orElse("");
    }

    /**
     * Los trabajos pendientes de un respaldo pueden haberse impreso después de hacerlo: imprimirlos otra vez pondría
     * dos papeles iguales en la urna. Quedan cancelados y se pueden reintentar uno a uno.
     */
    @EventListener(DatosRestaurados.class)
    void alRestaurar() {
        asegurarEstacion();
        estaciones.elegirImpresora(impresoraElegida);
        int cancelados = trabajos.cancelar(null, true,
            "Se restauró un respaldo. Compruebe si esta boleta ya se había impreso.", clock.instant());
        LOG.info("{} trabajos de impresión del respaldo cancelados", cancelados);
    }

    private void asegurarEstacion() {
        Path archivo = propiedades.archivoToken();
        try {
            if (!Files.exists(archivo) || Files.readString(archivo).isBlank()) {
                escribirToken(archivo);
            }
            String hash = hash(Files.readString(archivo).strip());
            if (estaciones.local().filter(e -> e.tokenHash().equals(hash)).isEmpty()) {
                estaciones.guardarToken(hash);
            }
        } catch (IOException e) {
            // Tiqueo funciona sin imprimir: la barra mostrará el agente sin conexión.
            LOG.error("No se pudo leer o crear el token del agente en {}", archivo, e);
        }
    }

    private static void escribirToken(Path archivo) throws IOException {
        byte[] azar = new byte[32];
        new SecureRandom().nextBytes(azar);
        Path parcial = archivo.resolveSibling(archivo.getFileName() + ".parcial");
        ArchivoPrivado.crear(parcial);
        Files.writeString(parcial, Base64.getUrlEncoder().withoutPadding().encodeToString(azar));
        Files.move(parcial, archivo, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Cambia el token; el agente lee el nuevo del archivo sin reiniciarse. */
    void renovarToken() {
        try {
            escribirToken(propiedades.archivoToken());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        asegurarEstacion();
    }

    /** Identificador de la estación, si el token es el suyo. */
    @Transactional(readOnly = true)
    public Optional<Long> autenticar(String token) {
        byte[] recibido = hash(token).getBytes(StandardCharsets.US_ASCII);
        return estaciones.local()
            .filter(e -> MessageDigest.isEqual(e.tokenHash().getBytes(StandardCharsets.US_ASCII), recibido))
            .map(Estacion::id);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ───────────── contacto ─────────────

    public Instrucciones latido(Latido latido) {
        ultimo = new Contacto(new Latido(latido.version(), latido.simulacion(),
            latido.impresoras() == null ? List.of() : List.copyOf(latido.impresoras()), latido.problema()),
            clock.instant());
        return new Instrucciones(impresoraElegida);
    }

    /** Último latido, si es reciente. */
    Optional<Latido> conectado() {
        Contacto contacto = ultimo;
        return contacto != null && contacto.en().plus(propiedades.sinContacto()).isAfter(clock.instant())
            ? Optional.of(contacto.latido()) : Optional.empty();
    }

    String impresora() {
        return impresoraElegida;
    }

    void elegirImpresora(String nombre) {
        estaciones.elegirImpresora(nombre);
        impresoraElegida = nombre;
    }

    // ───────────── trabajos ─────────────

    @Transactional
    public List<TrabajoAgente> tomar(long estacionId, int maximo) {
        Instant ahora = clock.instant();
        List<Long> ids = trabajos.tomar(estacionId, Math.clamp(maximo, 1, MAXIMO_LOTE), ahora,
            ahora.plus(propiedades.plazo()));
        if (ids.isEmpty()) {
            return List.of();
        }
        Ajustes ajustes = configuracion.ajustes();
        return trabajos.datos(ids).stream().map(d -> armar(d, ajustes, ahora)).toList();
    }

    @Transactional
    public void resultado(long estacionId, long trabajoId, boolean impreso, String error) {
        String detalle = impreso ? null : error == null || error.isBlank() ? "La impresora no respondió." : error.strip();
        if (detalle != null && detalle.length() > MAXIMO_ERROR) {
            detalle = detalle.substring(0, MAXIMO_ERROR);
        }
        if (trabajos.finalizar(trabajoId, estacionId, impreso, detalle, clock.instant()) == 0) {
            LOG.debug("Resultado repetido o tardío del trabajo {}", trabajoId);
        }
    }

    private TrabajoAgente armar(DatosImpresion d, Ajustes ajustes, Instant ahora) {
        Long logo = ajustes.logoActualizadoEn() == null ? null : ajustes.logoActualizadoEn().toEpochMilli();
        if (d.rifaId() == null) {
            return new TrabajoAgente(d.trabajoId(), d.tipo(), 1, ajustes.nombreVisible(), "Rifa de ejemplo",
                "Televisor 55\"", "000000", "José Ñáñez Pérez · ÁÉÍÓÚ áéíóú ü", "1098765432",
                ahora.atZone(clock.getZone()).toLocalDate(), ahora, null, ajustes.mensajeAgradecimiento(),
                "TIQUEO PRUEBA DE IMPRESORA - ESTE PAPEL NO PARTICIPA EN NINGUNA RIFA", logo);
        }
        String qr = firma.codigo(new CodigoQr(d.rifaId(), d.numero(), d.cedula(),
            CodigoQr.nombreParaQr(d.nombres(), d.apellidos()), d.copia(), d.claveFirmaId()));
        return new TrabajoAgente(d.trabajoId(), d.tipo(), d.copia(), ajustes.nombreVisible(), d.rifa(), d.premio(),
            String.format("%06d", d.numero()), d.nombres() + " " + d.apellidos(), d.cedula(), d.fechaSorteo(),
            d.entregadaEn(), d.autorizacion(), ajustes.mensajeAgradecimiento(), qr, logo);
    }
}
