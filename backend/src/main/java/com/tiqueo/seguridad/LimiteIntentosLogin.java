package com.tiqueo.seguridad;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.seguridad.config.SeguridadProperties;

/**
 * Límite de inicios de sesión fallidos por dirección IP (D-42). Complementa el bloqueo por cuenta
 * (5 intentos, D-33): frena a quien prueba muchas cuentas distintas desde el mismo equipo.
 *
 * <p>Se guarda en memoria: Tiqueo tiene un solo servidor y, si se reinicia, la cuenta vuelve a cero, lo
 * que es aceptable porque el bloqueo por cuenta sí queda en la base de datos.
 */
@Component
public class LimiteIntentosLogin {

    private static final int MAXIMO_DIRECCIONES = 10_000;

    private final Map<String, Deque<Instant>> fallosPorIp = new HashMap<>();
    private final SeguridadProperties propiedades;
    private final Clock clock;

    LimiteIntentosLogin(SeguridadProperties propiedades, Clock clock) {
        this.propiedades = propiedades;
        this.clock = clock;
    }

    /** Rechaza el intento con 429 si la dirección ya agotó sus intentos en la ventana. */
    public synchronized void verificar(String ip) {
        Instant ahora = clock.instant();
        Deque<Instant> fallos = vigentes(ip, ahora);
        if (fallos.size() >= propiedades.intentosPorIp()) {
            long minutos = Math.max(1, (Duration.between(ahora, fallos.peekFirst().plus(propiedades.ventanaIp()))
                .toSeconds() + 59) / 60);
            throw new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_INTENTOS",
                "Demasiados intentos fallidos desde este equipo. Espere " + minutos
                    + (minutos == 1 ? " minuto" : " minutos") + " e intente de nuevo.",
                Map.of("minutosRestantes", minutos));
        }
    }

    public synchronized void registrarFallo(String ip) {
        Instant ahora = clock.instant();
        if (fallosPorIp.size() >= MAXIMO_DIRECCIONES) {
            fallosPorIp.keySet().removeIf(otra -> vigentes(otra, ahora).isEmpty());
        }
        fallosPorIp.computeIfAbsent(ip, clave -> new ArrayDeque<>()).addLast(ahora);
    }

    /** Solo para pruebas: olvida todos los intentos. */
    public synchronized void reiniciar() {
        fallosPorIp.clear();
    }

    private Deque<Instant> vigentes(String ip, Instant ahora) {
        Deque<Instant> fallos = fallosPorIp.getOrDefault(ip, new ArrayDeque<>());
        Instant limite = ahora.minus(propiedades.ventanaIp());
        while (!fallos.isEmpty() && !fallos.peekFirst().isAfter(limite)) {
            fallos.pollFirst();
        }
        return fallos;
    }
}
