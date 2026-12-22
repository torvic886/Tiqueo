package com.tiqueo.compartido;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.tiqueo.compartido.error.ErrorNegocio;

/**
 * Modo mantenimiento: mientras se restaura un respaldo no se atiende ninguna otra petición (05_FLUJOS §F9).
 * También recuerda desde cuándo son válidas las sesiones, para cerrarlas todas después de restaurar.
 */
@Component
public class Mantenimiento {

    private static final long ESPERA_MS = 15_000;

    private final AtomicInteger enCurso = new AtomicInteger();
    private volatile boolean activo;
    private volatile long sesionesValidasDesde;

    /** Una petición quiere empezar. Si devuelve {@code true}, al terminar debe llamar a {@link #salir}. */
    public boolean entrar() {
        // Primero se cuenta y después se mira: así ninguna petición se cuela mientras se activa el modo.
        enCurso.incrementAndGet();
        if (activo) {
            enCurso.decrementAndGet();
            return false;
        }
        return true;
    }

    public void salir() {
        enCurso.decrementAndGet();
    }

    /** Ejecuta la tarea sola: espera a que terminen las demás peticiones y rechaza las nuevas. */
    public void ejecutar(Runnable tarea) {
        activo = true;
        try {
            esperarALasDemas();
            tarea.run();
        } finally {
            activo = false;
        }
    }

    /** Cierra todas las sesiones abiertas hasta ahora. */
    public void cerrarSesiones() {
        sesionesValidasDesde = System.currentTimeMillis();
    }

    /** @param creadaEn milisegundos en que el servidor creó la sesión */
    public boolean sesionVigente(long creadaEn) {
        return creadaEn > sesionesValidasDesde;
    }

    private void esperarALasDemas() {
        long limite = System.currentTimeMillis() + ESPERA_MS;
        // La petición que pidió el mantenimiento también está en curso.
        while (enCurso.get() > 1) {
            if (System.currentTimeMillis() > limite) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "TIQUEO_OCUPADO",
                    "Tiqueo está terminando otras operaciones. Espere un momento e intente de nuevo.");
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Espera interrumpida", e);
            }
        }
    }
}
