package com.tiqueo.configuracion;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.configuracion.infra.Certificados;
import com.tiqueo.configuracion.infra.Certificados.Servidor;
import com.tiqueo.configuracion.infra.ConectorRed;
import com.tiqueo.configuracion.infra.ConfiguracionJdbc;
import com.tiqueo.configuracion.infra.RedLocal;
import com.tiqueo.configuracion.infra.RedLocal.Firewall;

/** Acceso desde celulares y tablets de la red local (RF-CFG-08, D-36, D-37). Apagado por defecto. */
@Service
public class AccesoRedService {

    /** Ajuste de este equipo: al restaurar un respaldo no cambia. */
    static final String CLAVE = "acceso_red";

    private static final Logger LOG = LoggerFactory.getLogger(AccesoRedService.class);
    private static final Duration RENOVAR_ANTES = Duration.ofDays(30);
    /** Tiempo para que llegue la respuesta a quien apagó el acceso desde el propio celular. */
    private static final long ESPERA_AL_CERRAR_MS = 1000;

    private final ConfiguracionJdbc configuracion;
    private final AuditoriaService auditoria;
    private final Certificados certificados;
    private final ConectorRed conector;
    private final RedLocal red;
    private final ReentrantLock turno = new ReentrantLock();

    /** Para qué direcciones y hasta cuándo sirve el certificado en uso. */
    private volatile Emitido emitido;
    private volatile String error;

    AccesoRedService(ConfiguracionJdbc configuracion, AuditoriaService auditoria, Certificados certificados,
                     ConectorRed conector, RedLocal red) {
        this.configuracion = configuracion;
        this.auditoria = auditoria;
        this.certificados = certificados;
        this.conector = conector;
        this.red = red;
    }

    private record Emitido(List<String> direcciones, String equipo, Instant vence) {
    }

    /**
     * @param activo    lo que eligió el administrador
     * @param error     por qué no está abierto, si está activo
     * @param url       dirección para los celulares
     * @param urlNombre la misma con el nombre del equipo, que no cambia si cambia la IP
     * @param huella    huella del certificado que se instala en los celulares
     */
    public record Estado(boolean activo, String error, String url, String urlNombre, int puerto, String huella) {
    }

    public Estado estado() {
        boolean activo = activo();
        if (!activo || !conector.abierto()) {
            return new Estado(activo, activo ? error : null, null, null, conector.puerto(), null);
        }
        int puerto = conector.puerto();
        String equipo = emitido.equipo();
        return new Estado(true, null, red.principal().map(ip -> "https://" + ip + ":" + puerto).orElse(null),
            equipo.isEmpty() ? null : "https://" + equipo + ".local:" + puerto, puerto, huella());
    }

    public Firewall firewall() {
        return red.firewall();
    }

    /** @param desdeLaRed quien lo pide está conectado por el mismo puerto que se va a cerrar */
    public Estado cambiar(boolean activar, boolean desdeLaRed) {
        turno.lock();
        try {
            boolean cambia = activar != activo();
            if (activar && !conector.abierto()) {
                abrir();
                if (error != null) {
                    throw new ErrorNegocio(HttpStatus.CONFLICT, "ACCESO_NO_DISPONIBLE", error);
                }
            }
            if (cambia) {
                configuracion.guardarTexto(CLAVE, String.valueOf(activar), SesionActual.usuarioIdObligatorio());
                auditoria.registrar(activar ? "ACCESO_RED_ACTIVADO" : "ACCESO_RED_DESACTIVADO", "CONFIGURACION", null,
                    Map.of());
            }
            if (!activar) {
                error = null;
                if (desdeLaRed) {
                    CompletableFuture.delayedExecutor(ESPERA_AL_CERRAR_MS, TimeUnit.MILLISECONDS)
                        .execute(this::revisar);
                } else {
                    conector.cerrar();
                }
            }
            return estado();
        } finally {
            turno.unlock();
        }
    }

    /** Deja el puerto como debe estar: abierto si está activo, con un certificado para la dirección actual. */
    public void revisar() {
        turno.lock();
        try {
            if (!activo()) {
                conector.cerrar();
            } else if (!conector.abierto() || desactualizado()) {
                abrir();
            }
        } catch (RuntimeException e) {
            LOG.warn("No se pudo revisar el acceso desde la red: {}", e.getMessage());
        } finally {
            turno.unlock();
        }
    }

    /** Certificado que se instala en los celulares. Es público: no contiene ninguna clave. */
    public Optional<X509Certificate> certificado() {
        try {
            return certificados.autoridad();
        } catch (IOException | GeneralSecurityException e) {
            LOG.error("No se pudo leer la autoridad de certificación", e);
            return Optional.empty();
        }
    }

    private boolean activo() {
        return Boolean.parseBoolean(configuracion.textos().get(CLAVE));
    }

    private boolean desactualizado() {
        List<String> direcciones = red.direcciones();
        // Sin red no hay a quién atender: se conserva lo que hay hasta que vuelva.
        return !direcciones.isEmpty() && (!direcciones.equals(emitido.direcciones())
            || Instant.now().plus(RENOVAR_ANTES).isAfter(emitido.vence()));
    }

    private void abrir() {
        List<String> direcciones = red.direcciones();
        if (direcciones.isEmpty()) {
            conector.cerrar();
            error = "Este equipo no está conectado a una red local. Conéctelo al Wi-Fi o al cable de red.";
            return;
        }
        String equipo = red.equipo();
        try {
            Servidor servidor = certificados.emitir(equipo, direcciones,
                equipo.isEmpty() ? List.of() : List.of(equipo + ".local"));
            conector.abrir(servidor.almacen());
            emitido = new Emitido(direcciones, equipo, servidor.vence());
            error = null;
        } catch (GeneralSecurityException e) {
            LOG.error("No se pudo preparar el certificado", e);
            error = "No se pudo preparar el certificado de Tiqueo.";
        } catch (IOException e) {
            LOG.error("No se pudo abrir el acceso desde la red", e);
            error = "No se pudo abrir el puerto " + conector.puerto() + ". Puede que otro programa lo esté usando.";
        }
    }

    private String huella() {
        return certificado().map(c -> {
            try {
                return Certificados.huella(c);
            } catch (GeneralSecurityException e) {
                return null;
            }
        }).orElse(null);
    }
}
