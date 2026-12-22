package com.tiqueo.configuracion.infra;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Direcciones de este equipo en la red local y estado del Firewall de Windows. */
@Component
public class RedLocal {

    /** Nombre de la regla que crea el instalador o el comando que muestra Configuración → Acceso. */
    public static final String REGLA = "Tiqueo (red local)";

    private static final Logger LOG = LoggerFactory.getLogger(RedLocal.class);
    /** Dirección reservada para documentación: sirve para saber por dónde sale el equipo, sin enviar nada. */
    private static final InetSocketAddress AFUERA = new InetSocketAddress("192.0.2.1", 9);
    private static final int ESPERA_SEGUNDOS = 15;

    /** @param publica {@code null} si no se pudo averiguar; {@code regla} igual */
    public record Firewall(Boolean publica, Boolean regla) {
    }

    /** Dirección con la que los demás dispositivos ven a este equipo. */
    public Optional<String> principal() {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(AFUERA);
            if (esLocal(socket.getLocalAddress())) {
                return Optional.of(socket.getLocalAddress().getHostAddress());
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Sin ruta de salida: {}", e.getMessage());
        }
        return direcciones().stream().findFirst();
    }

    /** Todas las direcciones IPv4 privadas de este equipo, ordenadas. */
    public List<String> direcciones() {
        try {
            TreeSet<String> direcciones = new TreeSet<>();
            NetworkInterface.networkInterfaces().filter(RedLocal::encendida)
                .flatMap(NetworkInterface::inetAddresses).filter(RedLocal::esLocal)
                .forEach(ip -> direcciones.add(ip.getHostAddress()));
            return List.copyOf(direcciones);
        } catch (SocketException e) {
            LOG.warn("No se pudieron leer las direcciones de red", e);
            return List.of();
        }
    }

    /** Nombre del equipo en Windows. */
    public String equipo() {
        try {
            String nombre = InetAddress.getLocalHost().getHostName().toLowerCase(Locale.ROOT);
            int punto = nombre.indexOf('.');
            return (punto > 0 ? nombre.substring(0, punto) : nombre).replaceAll("[^a-z0-9-]", "");
        } catch (UnknownHostException e) {
            return "";
        }
    }

    /** Consulta a Windows; tarda uno o dos segundos. No cambia nada. */
    public Firewall firewall() {
        // Sin comillas dobles: Windows las quita al pasar el argumento.
        String guion = "$p = @(Get-NetConnectionProfile -ErrorAction SilentlyContinue | "
            + "Where-Object { $_.NetworkCategory -eq 'Public' }).Count; "
            + "$r = @(Get-NetFirewallRule -DisplayName '" + REGLA + "' -ErrorAction SilentlyContinue | "
            + "Where-Object { $_.Enabled -eq 'True' }).Count; ($p, $r) -join ' '";
        Process proceso = null;
        try {
            proceso = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", guion)
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            proceso.getOutputStream().close();
            if (proceso.waitFor(ESPERA_SEGUNDOS, TimeUnit.SECONDS)) {
                String[] partes = new String(proceso.getInputStream().readAllBytes(), StandardCharsets.US_ASCII)
                    .strip().split(" ");
                if (partes.length == 2) {
                    return new Firewall(Integer.parseInt(partes[0]) > 0, Integer.parseInt(partes[1]) > 0);
                }
            }
        } catch (IOException | NumberFormatException e) {
            LOG.warn("No se pudo consultar el firewall: {}", e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (proceso != null) {
                proceso.destroyForcibly();
            }
        }
        return new Firewall(null, null);
    }

    private static boolean encendida(NetworkInterface tarjeta) {
        try {
            return tarjeta.isUp() && !tarjeta.isLoopback();
        } catch (SocketException e) {
            return false;
        }
    }

    private static boolean esLocal(InetAddress direccion) {
        return direccion instanceof Inet4Address && direccion.isSiteLocalAddress();
    }
}
