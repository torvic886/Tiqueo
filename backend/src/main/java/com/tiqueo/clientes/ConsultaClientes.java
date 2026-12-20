package com.tiqueo.clientes;

import java.time.Instant;
import java.util.List;

/** Tipos de lectura que el módulo de clientes expone a la API y a otros módulos. */
public final class ConsultaClientes {

    private ConsultaClientes() {
    }

    /** Filtro de estado de la lista (chips del mockup). */
    public enum Filtro {
        TODOS, ACTIVOS, INACTIVOS, SIN_AUTORIZACION
    }

    /** Orden de la lista. */
    public enum Orden {
        NOMBRE, CEDULA, RECIENTES
    }

    /** Una fila de la lista de clientes. */
    public record Resumen(Long id, String cedula, String nombres, String apellidos, String telefono,
                         boolean activo, Instant autorizaDatosEn) {
    }

    /** Conteos para los chips, sobre todos los clientes (no dependen de la búsqueda). */
    public record Contadores(long total, long activos, long inactivos, long sinAutorizacion) {
    }

    public record Pagina(List<Resumen> elementos, long totalElementos, int pagina, int tamano,
                         Contadores contadores) {
    }

    /** Ficha completa del cliente (RF-CLI-05; el historial de boletas llega en F5). */
    public record Ficha(Long id, String cedula, String nombres, String apellidos, String telefono, boolean activo,
                        Instant autorizaDatosEn, Instant creadoEn, String creadoPorNombre, boolean importado,
                        Instant actualizadoEn, int version) {
    }
}
