package com.tiqueo.firma.dominio;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Contenido del QR de una boleta (04_ARQUITECTURA §6, D-13):
 * {@code TQ1|r=12|n=101|c=1098765432|nm=JUAN PEREZ|cp=1|k=3|s=<firma>}.
 * La firma cubre todo lo anterior a {@code |s=}.
 *
 * @param rifaId  rifa
 * @param numero  número de la boleta
 * @param cedula  cédula del participante
 * @param nombre  nombre en mayúsculas y sin tildes (ver {@link #nombreParaQr})
 * @param copia   número de copia (D-14)
 * @param claveId clave con que se firmó
 */
public record CodigoQr(long rifaId, long numero, String cedula, String nombre, int copia, long claveId) {

    public static final String PREFIJO = "TQ1";
    private static final int MAXIMO_NOMBRE = 40;

    /** Texto que se firma: todo menos la firma. */
    public String textoFirmado() {
        return PREFIJO + "|r=" + rifaId + "|n=" + numero + "|c=" + cedula + "|nm=" + nombre + "|cp=" + copia
            + "|k=" + claveId;
    }

    public String conFirma(String firma) {
        return textoFirmado() + "|s=" + firma;
    }

    /**
     * Nombre legible por cualquier lector: mayúsculas, sin tildes, sin los separadores {@code |} e {@code =}
     * y con máximo 40 caracteres, para que el QR siga siendo pequeño.
     */
    public static String nombreParaQr(String nombres, String apellidos) {
        String completo = (nombres + " " + apellidos).strip();
        String sinTildes = Normalizer.normalize(completo, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String limpio = sinTildes.toUpperCase(Locale.ROOT).replaceAll("[|=]", " ").replaceAll("\\s+", " ").strip();
        return limpio.length() > MAXIMO_NOMBRE ? limpio.substring(0, MAXIMO_NOMBRE).strip() : limpio;
    }

    /** Lee un QR. Vacío si el texto no tiene el formato de Tiqueo. La firma se devuelve aparte. */
    public static Optional<Leido> leer(String texto) {
        if (texto == null) {
            return Optional.empty();
        }
        String[] partes = texto.strip().split("\\|");
        if (partes.length != 8 || !PREFIJO.equals(partes[0])) {
            return Optional.empty();
        }
        Map<String, String> campos = new LinkedHashMap<>();
        for (int i = 1; i < partes.length; i++) {
            int igual = partes[i].indexOf('=');
            if (igual <= 0) {
                return Optional.empty();
            }
            campos.put(partes[i].substring(0, igual), partes[i].substring(igual + 1));
        }
        try {
            CodigoQr codigo = new CodigoQr(Long.parseLong(campos.get("r")), Long.parseLong(campos.get("n")),
                requerido(campos.get("c")), requerido(campos.get("nm")), Integer.parseInt(campos.get("cp")),
                Long.parseLong(campos.get("k")));
            return Optional.of(new Leido(codigo, requerido(campos.get("s"))));
        } catch (RuntimeException formatoInvalido) {
            return Optional.empty();
        }
    }

    private static String requerido(String valor) {
        if (valor == null || valor.isEmpty()) {
            throw new IllegalArgumentException("Campo vacío");
        }
        return valor;
    }

    /** QR leído: los datos y la firma que traía. */
    public record Leido(CodigoQr codigo, String firma) {
    }
}
