package com.tiqueo.configuracion.infra;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.tiqueo.configuracion.config.RespaldosProperties;

/**
 * Programas de PostgreSQL que hacen y restauran los respaldos. Trabajan con el dueño del esquema (D-32) y siempre
 * por entrada y salida estándar, de modo que sirven igual instalados en Windows que dentro de un contenedor.
 * La contraseña viaja en la variable {@code PGPASSWORD}, nunca en la línea de comandos.
 */
@Component
public class HerramientasPostgres {

    private static final Pattern URL = Pattern.compile("jdbc:postgresql://([^:/?]+)(?::(\\d+))?/([^?]+)(?:\\?.*)?");
    private static final String HISTORIAL = "COPY public.flyway_schema_history (";
    private static final int MAXIMO_ERROR = 4000;

    private final RespaldosProperties propiedades;
    private final String servidor;
    private final String puerto;
    private final String base;
    private final String usuario;
    private final String password;

    HerramientasPostgres(RespaldosProperties propiedades, @Value("${spring.datasource.url}") String url,
                         @Value("${spring.flyway.user}") String usuario,
                         @Value("${spring.flyway.password}") String password) {
        Matcher partes = URL.matcher(url);
        if (!partes.matches()) {
            throw new IllegalStateException("spring.datasource.url no tiene el formato esperado");
        }
        this.propiedades = propiedades;
        this.servidor = vacio(propiedades.servidor()) ? partes.group(1) : propiedades.servidor();
        this.puerto = propiedades.puerto() != null ? propiedades.puerto().toString()
            : partes.group(2) == null ? "5432" : partes.group(2);
        this.base = partes.group(3);
        this.usuario = usuario;
        this.password = password;
    }

    /** Un programa de PostgreSQL no terminó bien. El mensaje es técnico: va al registro, no a la pantalla. */
    public static class FalloPostgres extends RuntimeException {

        private static final long serialVersionUID = 1L;

        FalloPostgres(String mensaje) {
            super(mensaje);
        }

        FalloPostgres(String mensaje, Throwable causa) {
            super(mensaje, causa);
        }
    }

    /** Guarda toda la base en {@code destino}, en el formato comprimido de PostgreSQL. */
    public void respaldar(Path destino) {
        Programa programa = iniciar(null, Redirect.to(destino.toFile()), "pg_dump", conConexion("--format=custom"));
        programa.cerrarEntrada();
        programa.exigirExito();
    }

    /**
     * Lee el respaldo completo, para comprobar que no está dañado ni cortado.
     *
     * @return la versión del esquema (última migración de Flyway) con que se hizo
     */
    public String comprobar(Path respaldo) {
        Programa programa = iniciar(respaldo, Redirect.PIPE, "pg_restore", List.of("--file=-"));
        String version = null;
        // ISO-8859-1 no falla con ningún byte; aquí solo interesan textos ASCII.
        try (BufferedReader lineas = new BufferedReader(
                new InputStreamReader(programa.proceso.getInputStream(), StandardCharsets.ISO_8859_1))) {
            int columna = -1;
            for (String linea = lineas.readLine(); linea != null; linea = lineas.readLine()) {
                if (columna >= 0) {
                    if (linea.equals("\\.")) {
                        columna = -1;
                    } else {
                        String valor = linea.split("\t", -1)[columna];
                        version = valor.equals("\\N") ? version : valor;
                    }
                } else if (linea.startsWith(HISTORIAL)) {
                    String columnas = linea.substring(HISTORIAL.length(), linea.indexOf(')'));
                    columna = Arrays.asList(columnas.split(", ")).indexOf("version");
                }
            }
        } catch (IOException e) {
            programa.detener();
            throw new FalloPostgres("No se pudo leer el respaldo", e);
        }
        programa.exigirExito();
        if (version == null) {
            throw new FalloPostgres("El archivo no contiene una base de datos de Tiqueo");
        }
        return version;
    }

    /**
     * Reemplaza toda la base por la del respaldo en una sola transacción: o queda completa, o no cambia nada.
     * El {@code COMMIT} solo se envía cuando el respaldo se leyó entero; si algo se corta antes, PostgreSQL deshace.
     */
    public void restaurar(Path respaldo) {
        Programa lector = iniciar(respaldo, Redirect.PIPE, "pg_restore", List.of("--file=-"));
        Programa escritor = iniciar(null, Redirect.DISCARD, "psql",
            conConexion("--no-psqlrc", "--quiet", "--set=ON_ERROR_STOP=1", "--file=-"));
        IOException corte = null;
        try (OutputStream sql = escritor.proceso.getOutputStream()) {
            sql.write("""
                BEGIN;
                SET LOCAL lock_timeout = '20s';
                DROP SCHEMA public CASCADE;
                CREATE SCHEMA public;
                """.getBytes(StandardCharsets.US_ASCII));
            lector.proceso.getInputStream().transferTo(sql);
            lector.exigirExito();
            sql.write("\nCOMMIT;\n".getBytes(StandardCharsets.US_ASCII));
        } catch (IOException e) {
            // psql se detuvo antes de tiempo: su propio mensaje explica la causa.
            corte = e;
        } finally {
            lector.detener();
        }
        escritor.exigirExito();
        if (corte != null) {
            throw new FalloPostgres("Se interrumpió la restauración", corte);
        }
    }

    // ───────────── procesos ─────────────

    private List<String> conConexion(String... opciones) {
        List<String> argumentos = new ArrayList<>(List.of("--host=" + servidor, "--port=" + puerto,
            "--username=" + usuario, "--dbname=" + base, "--no-password"));
        argumentos.addAll(List.of(opciones));
        return argumentos;
    }

    private Programa iniciar(Path entrada, Redirect salida, String nombre, List<String> argumentos) {
        List<String> comando = new ArrayList<>(propiedades.prefijo());
        comando.add(vacio(propiedades.programas()) ? nombre : Path.of(propiedades.programas(), nombre).toString());
        comando.addAll(argumentos);
        ProcessBuilder constructor = new ProcessBuilder(comando).redirectOutput(salida);
        if (entrada != null) {
            constructor.redirectInput(entrada.toFile());
        }
        constructor.environment().put("PGPASSWORD", password);
        try {
            return new Programa(nombre, constructor.start(), propiedades.plazo().toMillis());
        } catch (IOException e) {
            throw new FalloPostgres("No se pudo ejecutar " + nombre, e);
        }
    }

    private static boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }

    /** Un programa en marcha: junta sus mensajes de error y lo detiene si supera el plazo. */
    private static final class Programa {

        private final String nombre;
        private final Process proceso;
        private final long plazoMs;
        private final CompletableFuture<String> errores;

        Programa(String nombre, Process proceso, long plazoMs) {
            this.nombre = nombre;
            this.proceso = proceso;
            this.plazoMs = plazoMs;
            this.errores = CompletableFuture.supplyAsync(this::leerErrores, tarea -> Thread.ofVirtual().start(tarea));
            proceso.onExit().orTimeout(plazoMs, TimeUnit.MILLISECONDS).exceptionally(e -> {
                proceso.destroyForcibly();
                return proceso;
            });
        }

        void cerrarEntrada() {
            try {
                proceso.getOutputStream().close();
            } catch (IOException e) {
                throw new FalloPostgres("No se pudo iniciar " + nombre, e);
            }
        }

        /** DETAIL y CONTEXT pueden traer filas completas, con cédulas y nombres: no pasan al registro (RNF-16). */
        private static String sinDatos(String errores) {
            return errores.lines().filter(l -> !l.contains("DETAIL:") && !l.contains("CONTEXT:"))
                .collect(Collectors.joining("\n")).strip();
        }

        void exigirExito() {
            try {
                if (!proceso.waitFor(plazoMs, TimeUnit.MILLISECONDS)) {
                    detener();
                    throw new FalloPostgres(nombre + " tardó demasiado");
                }
                if (proceso.exitValue() != 0) {
                    throw new FalloPostgres(nombre + " terminó con código " + proceso.exitValue() + ": "
                        + sinDatos(errores.join()));
                }
            } catch (InterruptedException e) {
                detener();
                Thread.currentThread().interrupt();
                throw new FalloPostgres(nombre + " se interrumpió", e);
            }
        }

        void detener() {
            if (proceso.isAlive()) {
                proceso.destroyForcibly();
            }
        }

        private String leerErrores() {
            StringBuilder texto = new StringBuilder();
            try (BufferedReader lineas = proceso.errorReader(StandardCharsets.UTF_8)) {
                for (String linea = lineas.readLine(); linea != null; linea = lineas.readLine()) {
                    if (texto.length() < MAXIMO_ERROR) {
                        texto.append(linea).append('\n');
                    }
                }
            } catch (IOException e) {
                texto.append(e.getMessage());
            }
            return texto.toString();
        }
    }
}
