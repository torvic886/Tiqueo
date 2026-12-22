package com.tiqueo.clientes;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.clientes.dominio.DatosCliente;
import com.tiqueo.clientes.infra.ImportacionClientesJdbc;
import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.SesionActual;

/**
 * Altas y cambios de clientes en bloque, para la importación desde Excel (RF-IMP). Los datos llegan ya
 * normalizados y validados con {@link DatosCliente}; la base de datos repite las mismas restricciones.
 */
@Service
public class ImportacionClientes {

    private final ImportacionClientesJdbc jdbc;
    private final AuditoriaService auditoria;
    private final Clock clock;

    ImportacionClientes(ImportacionClientesJdbc jdbc, AuditoriaService auditoria, Clock clock) {
        this.jdbc = jdbc;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    public record Alta(DatosCliente datos, boolean autorizaDatos) {
    }

    /** {@code campos}: los que cambian, para la auditoría. */
    public record Cambio(ClienteExistente cliente, DatosCliente datos, boolean autorizaDatos, List<String> campos) {
    }

    /** Clientes registrados con esas cédulas, por cédula. */
    @Transactional(readOnly = true)
    public Map<String, ClienteExistente> existentes(Collection<String> cedulas) {
        Map<String, ClienteExistente> porCedula = new LinkedHashMap<>();
        jdbc.porCedulas(cedulas).forEach(c -> porCedula.put(c.datos().cedula(), c));
        return porCedula;
    }

    /**
     * Impide altas y ediciones de clientes hasta que termine la transacción, para que lo que se comprobó siga
     * siendo cierto al guardar. No detiene las consultas ni la entrega de boletas.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void bloquearCambios() {
        jdbc.bloquear();
    }

    /** Guarda las altas y los cambios de una importación. Los cambios quedan en la auditoría de cada cliente. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(long importacionId, List<Alta> altas, List<Cambio> cambios) {
        Instant ahora = clock.instant();
        int creados = jdbc.insertar(importacionId, altas, SesionActual.usuarioIdObligatorio(), ahora);
        int actualizados = jdbc.actualizar(cambios, ahora);
        if (creados != altas.size() || actualizados != cambios.size()) {
            throw new IllegalStateException("La importación no guardó todas las filas previstas");
        }
        Map<Long, Map<String, Object>> detalles = new LinkedHashMap<>();
        cambios.forEach(c -> detalles.put(c.cliente().id(), Map.of("campos", c.campos(), "desdeExcel", true)));
        auditoria.registrarVarios("CLIENTE_EDITADO", ClientesService.ENTIDAD, detalles);
    }
}
