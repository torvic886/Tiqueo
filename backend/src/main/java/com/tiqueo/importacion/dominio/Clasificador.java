package com.tiqueo.importacion.dominio;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.tiqueo.clientes.ClienteExistente;
import com.tiqueo.clientes.dominio.DatosCliente;
import com.tiqueo.importacion.dominio.FilaRevisada.Cambio;

/** Clasifica las filas del archivo contra los clientes registrados (RF-IMP-03, RN-IMP-02). No guarda nada. */
public final class Clasificador {

    private static final Set<String> AFIRMATIVOS = Set.of("si", "s", "x", "1", "true", "verdadero", "yes", "autoriza",
        "autorizo");

    private Clasificador() {
    }

    public static DatosCliente datos(FilaExcel fila, Map<Campo, Integer> mapeo) {
        if (mapeo.containsKey(Campo.NOMBRE_COMPLETO)) {
            NombreCompleto nombre = NombreCompleto.separar(fila.celda(mapeo.get(Campo.NOMBRE_COMPLETO)));
            return DatosCliente.normalizar(fila.celda(mapeo.get(Campo.CEDULA)), nombre.nombres(), nombre.apellidos(),
                fila.celda(mapeo.get(Campo.TELEFONO)));
        }
        return DatosCliente.normalizar(fila.celda(mapeo.get(Campo.CEDULA)), fila.celda(mapeo.get(Campo.NOMBRES)),
            fila.celda(mapeo.get(Campo.APELLIDOS)), fila.celda(mapeo.get(Campo.TELEFONO)));
    }

    public static List<FilaRevisada> clasificar(List<FilaExcel> filas, Map<Campo, Integer> mapeo,
                                                Map<String, ClienteExistente> existentes) {
        // Cédula → fila en que aparece por primera vez con datos importables.
        Map<String, Integer> vistas = new HashMap<>();
        List<FilaRevisada> resultado = new ArrayList<>(filas.size());
        for (FilaExcel fila : filas) {
            resultado.add(clasificar(fila, mapeo, existentes, vistas));
        }
        return resultado;
    }

    private static FilaRevisada clasificar(FilaExcel fila, Map<Campo, Integer> mapeo,
                                           Map<String, ClienteExistente> existentes, Map<String, Integer> vistas) {
        DatosCliente datos = datos(fila, mapeo);
        boolean autoriza = AFIRMATIVOS.contains(Campo.normalizar(fila.celda(mapeo.get(Campo.AUTORIZACION))));

        List<String> faltantes = new ArrayList<>();
        agregarSiFalta(faltantes, datos.cedula(), "la cédula");
        agregarSiFalta(faltantes, datos.nombres(), "los nombres");
        agregarSiFalta(faltantes, datos.apellidos(), "los apellidos");
        agregarSiFalta(faltantes, datos.telefono(), "el teléfono");
        if (!faltantes.isEmpty()) {
            return error(fila, EstadoFila.INCOMPLETA, datos, autoriza, "Falta: " + String.join(", ", faltantes) + ".");
        }
        Map<String, String> errores = datos.errores();
        if (!errores.isEmpty()) {
            return error(fila, EstadoFila.INVALIDA, datos, autoriza, String.join(" ", errores.entrySet().stream()
                .map(e -> e.getValue().startsWith("Máximo") ? "Texto muy largo en " + e.getKey() + "." : e.getValue())
                .toList()));
        }
        Integer anterior = vistas.putIfAbsent(datos.cedula(), fila.numero());
        if (anterior != null) {
            return error(fila, EstadoFila.DUPLICADA, datos, autoriza,
                "La cédula ya está en la fila " + anterior + " de este archivo.");
        }
        ClienteExistente existente = existentes.get(datos.cedula());
        if (existente == null) {
            return new FilaRevisada(fila, EstadoFila.NUEVA, datos, autoriza, null, null, List.of());
        }
        if (mapeo.containsKey(Campo.NOMBRE_COMPLETO) && completo(datos).equals(completo(existente.datos()))) {
            // El mismo nombre: vale la división que ya tiene Tiqueo, que alguien pudo corregir.
            datos = new DatosCliente(datos.cedula(), existente.datos().nombres(), existente.datos().apellidos(),
                datos.telefono());
        }
        List<Cambio> cambios = cambios(existente, datos, autoriza);
        return new FilaRevisada(fila, cambios.isEmpty() ? EstadoFila.IGUAL : EstadoFila.CON_CAMBIOS, datos, autoriza,
            null, existente, cambios);
    }

    private static String completo(DatosCliente datos) {
        return datos.nombres() + " " + datos.apellidos();
    }

    private static List<Cambio> cambios(ClienteExistente existente, DatosCliente nuevo, boolean autoriza) {
        DatosCliente actual = existente.datos();
        List<Cambio> cambios = new ArrayList<>();
        comparar(cambios, Campo.NOMBRES, actual.nombres(), nuevo.nombres());
        comparar(cambios, Campo.APELLIDOS, actual.apellidos(), nuevo.apellidos());
        comparar(cambios, Campo.TELEFONO, actual.telefono(), nuevo.telefono());
        // El archivo puede agregar la autorización, pero nunca la quita.
        if (autoriza && !existente.autorizaDatos()) {
            comparar(cambios, Campo.AUTORIZACION, "Pendiente", "Sí");
        }
        return cambios;
    }

    private static void comparar(List<Cambio> cambios, Campo campo, String actual, String nuevo) {
        if (!actual.equals(nuevo)) {
            cambios.add(new Cambio(campo.clave(), campo.etiqueta(), actual, nuevo));
        }
    }

    private static void agregarSiFalta(List<String> faltantes, String valor, String nombre) {
        if (valor.isEmpty()) {
            faltantes.add(nombre);
        }
    }

    private static FilaRevisada error(FilaExcel fila, EstadoFila estado, DatosCliente datos, boolean autoriza,
                                      String motivo) {
        return new FilaRevisada(fila, estado, datos, autoriza, motivo, null, List.of());
    }
}
