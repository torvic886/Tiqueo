package com.tiqueo.firma.dominio;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Contenido del QR de una boleta (04_ARQUITECTURA §6, D-13): primero el nombre y la cédula, para leerlos con cualquier
 * celular, y después el código que comprueba Tiqueo:
 * {@code JUAN PEREZ CC 1098765432 TQ2.<rifa>.<número>.<copia>.<clave>.<firma>}. La firma cubre todo lo anterior.
 *
 * <p>Solo usa mayúsculas, dígitos, espacio y punto: el QR queda más pequeño y un lector USB los escribe igual con el
 * teclado en español o en inglés.
 *
 * @param rifaId  rifa
 * @param numero  número de la boleta
 * @param cedula  cédula del participante
 * @param nombre  nombre en mayúsculas y sin tildes (ver {@link #nombreParaQr})
 * @param copia   número de copia (D-14)
 * @param claveId clave con que se firmó
 */
public record CodigoQr(long rifaId, long numero, String cedula, String nombre, int copia, long claveId) {

    private static final String PREFIJO = "TQ2";
    private static final int MAXIMO_NOMBRE = 40;
    private static final Pattern FORMATO = Pattern.compile(
        "(.+) CC (\\d+) " + PREFIJO + "\\.(\\d+)\\.(\\d+)\\.(\\d+)\\.(\\d+)\\.([0-9A-V]+)");

    /** Texto que se firma: todo menos la firma. */
    public String textoFirmado() {
        return nombre + " CC " + cedula + " " + PREFIJO + "." + rifaId + "." + numero + "." + copia + "." + claveId;
    }

    public String conFirma(String firma) {
        return textoFirmado() + "." + firma;
    }

    /** Nombre en mayúsculas, sin tildes ni signos y con máximo 40 caracteres, para que el QR siga siendo pequeño. */
    public static String nombreParaQr(String nombres, String apellidos) {
        String sinTildes = Normalizer.normalize(nombres + " " + apellidos, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "");
        String limpio = sinTildes.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", " ").strip();
        if (limpio.isEmpty()) {
            return "PARTICIPANTE";
        }
        return limpio.length() > MAXIMO_NOMBRE ? limpio.substring(0, MAXIMO_NOMBRE).strip() : limpio;
    }

    /**
     * Lee un QR. Vacío si el texto no tiene el formato de Tiqueo. La firma se devuelve aparte. No distingue
     * mayúsculas: un lector USB las invierte si el teclado tiene Bloq Mayús.
     */
    public static Optional<Leido> leer(String texto) {
        if (texto == null) {
            return Optional.empty();
        }
        Matcher m = FORMATO.matcher(texto.strip().toUpperCase(Locale.ROOT));
        if (!m.matches()) {
            return Optional.empty();
        }
        try {
            CodigoQr codigo = new CodigoQr(Long.parseLong(m.group(3)), Long.parseLong(m.group(4)), m.group(2),
                m.group(1), Integer.parseInt(m.group(5)), Long.parseLong(m.group(6)));
            return Optional.of(new Leido(codigo, m.group(7)));
        } catch (NumberFormatException demasiadoLargo) {
            return Optional.empty();
        }
    }

    /** QR leído: los datos y la firma que traía. */
    public record Leido(CodigoQr codigo, String firma) {
    }
}
