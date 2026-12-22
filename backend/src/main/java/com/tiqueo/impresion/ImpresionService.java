package com.tiqueo.impresion;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.impresion.infra.TrabajosJdbc;

/**
 * Trabajos de impresión de las boletas (RF-PRN), para quien las entrega, reimprime o anula. La cola se consulta en
 * {@link ColaService} y el agente la atiende con {@link AgenteService}.
 * La impresión es independiente de la asignación: un fallo de impresión nunca toca las boletas (RN-PRN-01).
 */
@Service
public class ImpresionService {

    /** Estado de impresión de una boleta, tomado de su trabajo más reciente. */
    public enum EstadoImpresion { PENDIENTE, EN_PROCESO, IMPRESO, FALLIDO, CANCELADO }

    /** Un trabajo de impresión de una boleta: el original o una reimpresión (RF-HIS-02). */
    public record Trabajo(long id, String tipo, int copia, String motivo, EstadoImpresion estado, int intentos,
                          String error, String solicitadoPor, Instant creadoEn, Instant finalizadoEn) {
    }

    public record UltimoTrabajo(long id, EstadoImpresion estado, String error) {
    }

    private final TrabajosJdbc trabajos;
    private final Clock clock;

    ImpresionService(TrabajosJdbc trabajos, Clock clock) {
        this.trabajos = trabajos;
        this.clock = clock;
    }

    /** Encola la impresión de todas las boletas de una entrega, dentro de la transacción de la entrega. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int encolarEntrega(long entregaId, long usuarioId) {
        return trabajos.encolarOriginales(entregaId, usuarioId);
    }

    @Transactional(readOnly = true)
    public Map<Long, EstadoImpresion> estados(Collection<Long> boletas) {
        Map<Long, EstadoImpresion> resultado = new java.util.HashMap<>();
        ultimos(boletas).forEach((boleta, trabajo) -> resultado.put(boleta, trabajo.estado()));
        return resultado;
    }

    /** El trabajo más reciente de cada boleta. */
    @Transactional(readOnly = true)
    public Map<Long, UltimoTrabajo> ultimos(Collection<Long> boletas) {
        return trabajos.masReciente(boletas);
    }

    /** Trabajos de una boleta, del más antiguo al más reciente. */
    @Transactional(readOnly = true)
    public List<Trabajo> trabajos(long boletaId) {
        return trabajos.deBoleta(boletaId);
    }

    /** Encola una copia nueva, dentro de la transacción que aumentó el número de copia (RN-PRN-03). */
    @Transactional(propagation = Propagation.MANDATORY)
    public long encolarReimpresion(long boletaId, int copia, String motivo, long usuarioId) {
        return trabajos.encolarReimpresion(boletaId, copia, motivo, usuarioId);
    }

    /** La boleta está en cola o imprimiéndose. */
    @Transactional(readOnly = true)
    public boolean sinTerminar(long boletaId) {
        return trabajos.sinTerminar(boletaId);
    }

    /** Una boleta anulada ya no debe salir por la impresora. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelar(long boletaId, String detalle) {
        trabajos.cancelar(boletaId, true, detalle, clock.instant());
    }
}
