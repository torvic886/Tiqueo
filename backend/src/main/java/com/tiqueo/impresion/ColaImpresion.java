package com.tiqueo.impresion;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.tiqueo.impresion.ImpresionService.EstadoImpresion;

/** Consultas de la cola y del estado de la impresora (RF-PRN-06 a 08). */
public final class ColaImpresion {

    private ColaImpresion() {
    }

    public enum Situacion {
        /** El agente no responde. */
        SIN_AGENTE,
        /** El agente responde, pero falta elegir la impresora. */
        SIN_ELEGIR,
        /** La impresora no está lista: sin papel, apagada, tapa abierta. */
        CON_PROBLEMA,
        LISTA
    }

    /** Lo que muestra la barra superior. {@code detalle} explica el problema, si lo hay. */
    public record EstadoImpresora(Situacion situacion, String impresora, String detalle, boolean simulacion,
                                  long enCola, long fallidas) {
    }

    /** Configuración → Impresora (ADM). */
    public record AjustesImpresora(EstadoImpresora estado, List<String> disponibles, String versionAgente) {
    }

    public record FiltrosCola(Long rifaId, EstadoImpresion estado, String tipo, String numeroOCedula, LocalDate desde,
                              LocalDate hasta) {
    }

    /** Un trabajo en la lista de la cola. Los datos de la boleta faltan en una prueba de impresora. */
    public record FilaTrabajo(long id, String tipo, EstadoImpresion estado, Integer copia, String motivo, int intentos,
                              String error, Long boletaId, Long numero, String rifa, String cliente,
                              String solicitadoPor, Instant creadoEn, Instant finalizadoEn, boolean reintentable) {
    }

    public record PaginaTrabajos(List<FilaTrabajo> elementos, long total, int pagina, int tamano) {
    }
}
