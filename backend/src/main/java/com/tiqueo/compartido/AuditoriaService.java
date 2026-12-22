package com.tiqueo.compartido;

import java.util.Map;

import org.springframework.stereotype.Service;

import com.tiqueo.compartido.infra.AuditoriaJdbc;

/**
 * Registro de operaciones importantes (RF-CFG-06). Solo inserta: la base de datos impide
 * modificar o borrar eventos (V1, permisos de {@code tiqueo_app}).
 *
 * <p>Participa en la transacción de quien lo llama: si la operación se deshace, el evento también.
 */
@Service
public class AuditoriaService {

    private final AuditoriaJdbc auditoriaJdbc;

    AuditoriaService(AuditoriaJdbc auditoriaJdbc) {
        this.auditoriaJdbc = auditoriaJdbc;
    }

    /** Registra el evento a nombre del usuario en sesión (o del sistema si no hay sesión). */
    public void registrar(String accion, String entidad, Long entidadId, Map<String, ?> detalle) {
        registrarComo(SesionActual.usuarioId().orElse(null), accion, entidad, entidadId, detalle);
    }

    /** Registra la misma acción sobre varios registros, con el detalle de cada uno (operaciones en bloque). */
    public void registrarVarios(String accion, String entidad, Map<Long, ? extends Map<String, ?>> detallePorId) {
        auditoriaJdbc.insertarVarios(SesionActual.usuarioId().orElse(null), accion, entidad, detallePorId);
    }

    /** Registra el evento a nombre de un usuario explícito (por ejemplo, durante el inicio de sesión). */
    public void registrarComo(Long usuarioId, String accion, String entidad, Long entidadId, Map<String, ?> detalle) {
        auditoriaJdbc.insertar(usuarioId, accion, entidad, entidadId, detalle);
    }
}
