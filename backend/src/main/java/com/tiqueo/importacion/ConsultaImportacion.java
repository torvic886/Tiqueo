package com.tiqueo.importacion;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.tiqueo.importacion.dominio.EstadoFila;
import com.tiqueo.importacion.dominio.FilaRevisada.Cambio;

/** Datos que la importación muestra en cada paso (05_FLUJOS F6). */
public final class ConsultaImportacion {

    private ConsultaImportacion() {
    }

    public record Columna(int indice, String letra, String titulo, List<String> ejemplos) {
    }

    /** Paso 2: columnas del archivo y relación propuesta (campo → índice de columna). */
    public record Archivo(String token, String nombre, List<String> hojas, String hoja, int filaEncabezado,
                          int totalFilas, List<Columna> columnas, Map<String, Integer> mapeo) {
    }

    /** Paso 3: cuántas filas hay de cada clase. */
    public record VistaPrevia(int totalFilas, Map<EstadoFila, Integer> contadores) {
    }

    public record Fila(int numero, String cedula, String nombres, String apellidos, String telefono, boolean autoriza,
                       EstadoFila estado, String motivo, List<Cambio> cambios) {
    }

    public record PaginaFilas(List<Fila> elementos, long totalElementos, int pagina, int tamano) {
    }

    /** Paso 4. {@code omitidosPorCambio}: filas aceptadas que ya no se pudieron aplicar porque el cliente cambió. */
    public record Resultado(long id, int totalFilas, int creados, int actualizados, int omitidos, int conError,
                            int omitidosPorCambio) {
    }

    public record Importacion(long id, String archivo, String hoja, int totalFilas, int creados, int actualizados,
                              int omitidos, int conError, String usuario, Instant creadoEn) {
    }

    public record PaginaImportaciones(List<Importacion> elementos, long totalElementos, int pagina, int tamano) {
    }
}
