package com.tiqueo.entregas;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.tiqueo.impresion.ImpresionService.EstadoImpresion;
import com.tiqueo.impresion.ImpresionService.Trabajo;

/** Tipos de lectura del historial de boletas y entregas (RF-HIS). */
public final class ConsultaBoletas {

    private ConsultaBoletas() {
    }

    public enum FiltroEstado { TODAS, EMITIDAS, ANULADAS }

    /**
     * Filtros combinables; {@code null} significa "todos".
     *
     * @param numeroOCedula solo dígitos: coincide con el número exacto o con la cédula exacta
     * @param desde         primer día incluido (hora de Colombia)
     * @param hasta         último día incluido
     */
    public record Filtros(Long rifaId, Long premioId, Long clienteId, Long usuarioId, String numeroOCedula,
                          LocalDate desde, LocalDate hasta) {
    }

    /** {@code impresion} es el estado del trabajo más reciente de la boleta. */
    public record FilaHistorial(long id, long numero, long rifaId, String rifa, String premio, long clienteId,
                                String cedula, String cliente, String usuario, Instant creadoEn, int copia,
                                String estado, EstadoImpresion impresion) {
    }

    /** Conteos con los mismos filtros, sin contar el de estado. */
    public record Contadores(long total, long emitidas, long anuladas) {
    }

    /** Boletas de un cliente en una rifa (RF-CLI-05). {@code emitidas} son las que participan. */
    public record BoletasRifa(long rifaId, String rifa, LocalDate fechaSorteo, long emitidas, long anuladas) {
    }

    public record PaginaBoletas(List<FilaHistorial> elementos, long totalElementos, int pagina, int tamano,
                                Contadores contadores) {
    }

    public record EntregaHistorial(long id, String rifa, String premio, long clienteId, String cedula, String cliente,
                                   String usuario, int cantidad, long numeroDesde, long numeroHasta, Instant creadoEn,
                                   int anuladas) {
    }

    public record PaginaEntregas(List<EntregaHistorial> elementos, long totalElementos, int pagina, int tamano) {
    }

    public record Anulacion(String motivo, String usuario, Instant creadoEn) {
    }

    /** Detalle de una boleta (RF-HIS-02). {@code anulacion} es {@code null} si está vigente. */
    public record DetalleBoleta(long id, long numero, String estado, int copia, long rifaId, String rifa,
                                String premio, long clienteId, String cedula, String cliente, long entregaId,
                                int entregaCantidad, long entregaDesde, long entregaHasta, String usuario,
                                Instant creadoEn, Anulacion anulacion, boolean ganadora,
                                List<Trabajo> trabajos) {
    }
}
