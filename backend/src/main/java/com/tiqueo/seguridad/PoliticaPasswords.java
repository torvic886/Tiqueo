package com.tiqueo.seguridad;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.tiqueo.compartido.error.ErrorNegocio;

/**
 * Reglas de contraseña (RF-SEG, D-42): mínimo 8 caracteres y rechazo de contraseñas filtradas o fáciles de
 * adivinar. Tiqueo funciona sin internet, así que la lista de contraseñas comunes viaja con la aplicación
 * ({@code seguridad/contrasenas-comunes.txt}) en lugar de consultarse en un servicio externo.
 */
@Component
public class PoliticaPasswords {

    static final int MINIMO = 8;
    static final int MAXIMO_BYTES = 72;

    private static final String SECUENCIAS = "01234567890 abcdefghijklmnopqrstuvwxyz qwertyuiop asdfghjklñ zxcvbnm";

    private final Set<String> comunes;

    public PoliticaPasswords() {
        this.comunes = cargar("seguridad/contrasenas-comunes.txt");
    }

    /**
     * Valida una contraseña nueva.
     *
     * @param password contraseña propuesta
     * @param usuario  nombre de usuario de la cuenta, para impedir que la contraseña lo contenga
     */
    public void validar(String password, String usuario) {
        if (password == null || password.codePointCount(0, password.length()) < MINIMO) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "PASSWORD_DEBIL",
                "La contraseña debe tener al menos 8 caracteres.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAXIMO_BYTES) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "PASSWORD_LARGA",
                "La contraseña es demasiado larga (máximo 72 caracteres).");
        }
        String minusculas = password.toLowerCase(Locale.ROOT);
        String nombre = usuario == null ? "" : usuario.strip().toLowerCase(Locale.ROOT);
        if (nombre.length() >= 3 && minusculas.contains(nombre)) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "PASSWORD_CON_USUARIO",
                "La contraseña no puede contener el nombre de usuario.");
        }
        if (esComun(minusculas)) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "PASSWORD_COMUN",
                "Esa contraseña es muy común o aparece en filtraciones conocidas. Elija otra más difícil de adivinar.");
        }
    }

    boolean esComun(String minusculas) {
        if (comunes.contains(minusculas) || minusculas.chars().distinct().count() <= 2
                || esSecuencia(minusculas)) {
            return true;
        }
        String base = sinNumerosNiSimbolosEnLosExtremos(minusculas);
        if (base.isEmpty()) {
            return false;
        }
        String legible = deshacerSustituciones(base);
        return comunes.contains(base) || comunes.contains(legible) || legible.chars().distinct().count() <= 2
            || esSecuencia(legible);
    }

    /** "12345678", "abcdefgh", "qwertyui" y las mismas al revés. */
    private static boolean esSecuencia(String texto) {
        String alReves = new StringBuilder(texto).reverse().toString();
        return texto.length() >= 4 && (SECUENCIAS.contains(texto) || SECUENCIAS.contains(alReves));
    }

    /** "colombia2026" → "colombia"; "123maria!" → "maria". */
    private static String sinNumerosNiSimbolosEnLosExtremos(String texto) {
        int inicio = 0;
        int fin = texto.length();
        while (inicio < fin && !Character.isLetter(texto.charAt(inicio))) {
            inicio++;
        }
        while (fin > inicio && !Character.isLetter(texto.charAt(fin - 1))) {
            fin--;
        }
        return texto.substring(inicio, fin);
    }

    /** "p@ssw0rd" → "password". */
    private static String deshacerSustituciones(String texto) {
        StringBuilder legible = new StringBuilder(texto.length());
        for (char c : texto.toCharArray()) {
            legible.append(switch (c) {
                case '@', '4' -> 'a';
                case '3' -> 'e';
                case '0' -> 'o';
                case '1', '!' -> 'i';
                case '$', '5' -> 's';
                case '7' -> 't';
                default -> c;
            });
        }
        return legible.toString();
    }

    private static Set<String> cargar(String ruta) {
        Set<String> palabras = new HashSet<>();
        try (BufferedReader lector = new BufferedReader(
                new InputStreamReader(new ClassPathResource(ruta).getInputStream(), StandardCharsets.UTF_8))) {
            lector.lines().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#"))
                .map(l -> l.toLowerCase(Locale.ROOT)).forEach(palabras::add);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer la lista de contraseñas comunes", e);
        }
        return Set.copyOf(palabras);
    }
}
