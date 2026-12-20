package com.tiqueo.clientes.dominio;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Datos editables de un cliente, ya normalizados (RN-CLI-01 y RN-CLI-02):
 * <ul>
 *   <li>Cédula: se quitan puntos, espacios y guiones; quedan de 4 a 10 dígitos.</li>
 *   <li>Teléfono: se quitan espacios, guiones, puntos y paréntesis; quedan de 7 a 10 dígitos.</li>
 *   <li>Nombres y apellidos: sin espacios sobrantes; obligatorios; máximo 80 caracteres.</li>
 * </ul>
 * Las mismas reglas están en la base de datos (V2) y en el frontend.
 */
public record DatosCliente(String cedula, String nombres, String apellidos, String telefono) {

    private static final Pattern CEDULA = Pattern.compile("^[0-9]{4,10}$");
    private static final Pattern TELEFONO = Pattern.compile("^[0-9]{7,10}$");
    private static final int MAX_NOMBRE = 80;

    /** Normaliza lo que digitó el usuario o vino de un archivo. No valida. */
    public static DatosCliente normalizar(String cedula, String nombres, String apellidos, String telefono) {
        return new DatosCliente(normalizarCedula(cedula), normalizarNombre(nombres), normalizarNombre(apellidos),
            soloDigitos(telefono, "[\\s.\\-()]"));
    }

    /** Cédula como se guarda: sin puntos, espacios ni guiones (RN-CLI-01). */
    public static String normalizarCedula(String cedula) {
        return soloDigitos(cedula, "[\\s.\\-]");
    }

    public static boolean cedulaValida(String cedulaNormalizada) {
        return cedulaNormalizada != null && CEDULA.matcher(cedulaNormalizada).matches();
    }

    /** Errores por campo, vacío si los datos cumplen las reglas. */
    public Map<String, String> errores() {
        Map<String, String> errores = new LinkedHashMap<>();
        if (!cedulaValida(cedula)) {
            errores.put("cedula", "La cédula debe tener de 4 a 10 dígitos.");
        }
        validarNombre(errores, "nombres", nombres, "Escriba los nombres.");
        validarNombre(errores, "apellidos", apellidos, "Escriba los apellidos.");
        if (telefono == null || !TELEFONO.matcher(telefono).matches()) {
            errores.put("telefono", "El teléfono debe tener de 7 a 10 dígitos.");
        }
        return errores;
    }

    private static void validarNombre(Map<String, String> errores, String campo, String valor, String faltante) {
        if (valor == null || valor.isEmpty()) {
            errores.put(campo, faltante);
        } else if (valor.length() > MAX_NOMBRE) {
            errores.put(campo, "Máximo " + MAX_NOMBRE + " caracteres.");
        }
    }

    private static String normalizarNombre(String valor) {
        return valor == null ? "" : valor.strip().replaceAll("\\s+", " ");
    }

    private static String soloDigitos(String valor, String separadores) {
        return valor == null ? "" : valor.replaceAll(separadores, "");
    }
}
