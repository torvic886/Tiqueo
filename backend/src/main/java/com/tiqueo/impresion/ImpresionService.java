package com.tiqueo.impresion;

import java.util.Collection;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.impresion.infra.TrabajosJdbc;

/**
 * Cola de impresión (RF-PRN). En F5 solo encola; el agente que toma los trabajos llega en F6.
 * La impresión es independiente de la asignación: un fallo de impresión nunca toca las boletas (RN-PRN-01).
 */
@Service
public class ImpresionService {

    /** Estado de impresión de una boleta, tomado de su trabajo más reciente. */
    public enum EstadoImpresion { PENDIENTE, EN_PROCESO, IMPRESO, FALLIDO }

    private final TrabajosJdbc trabajos;

    ImpresionService(TrabajosJdbc trabajos) {
        this.trabajos = trabajos;
    }

    /** Encola la impresión de todas las boletas de una entrega, dentro de la transacción de la entrega. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int encolarEntrega(long entregaId, long usuarioId) {
        return trabajos.encolarOriginales(entregaId, usuarioId);
    }

    @Transactional(readOnly = true)
    public Map<Long, EstadoImpresion> estados(Collection<Long> boletas) {
        Map<Long, EstadoImpresion> resultado = new java.util.HashMap<>();
        trabajos.estadoMasReciente(boletas).forEach((boleta, estado) -> resultado.put(boleta, EstadoImpresion.valueOf(estado)));
        return resultado;
    }
}
