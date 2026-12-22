package com.tiqueo.soporte;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.tiqueo.seguridad.LimiteIntentosLogin;

/**
 * Base de las pruebas de integración: PostgreSQL 17 real (Testcontainers) con los mismos dos usuarios
 * que producción (D-32). Flyway migra como {@code tiqueo_owner}; la aplicación usa {@code tiqueo_app}.
 * Un solo contenedor para todas las clases de prueba.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PruebaIntegracion.ConfigPrueba.class)
public abstract class PruebaIntegracion {

    public static final Instant INICIO = Instant.parse("2026-12-19T15:00:00Z");

    @SuppressWarnings("resource") // Contenedor compartido; Testcontainers (Ryuk) lo elimina al terminar
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.12-bookworm")
        .withInitScript("roles-test.sql");

    /** Carpeta de respaldos de las pruebas. */
    protected static final Path RESPALDOS = carpetaTemporal();
    private static final Path CERTIFICADOS = carpetaTemporal();
    protected static final Path TOKEN_AGENTE = CERTIFICADOS.resolve("agente.token");

    static {
        POSTGRES.start();
    }

    private static Path carpetaTemporal() {
        try {
            return Files.createTempDirectory("tiqueo-pruebas");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", () -> "tiqueo_app");
        registro.add("spring.datasource.password", () -> "app_test");
        registro.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registro.add("spring.flyway.user", () -> "tiqueo_owner");
        registro.add("spring.flyway.password", () -> "owner_test");
        // Los programas de respaldo se ejecutan dentro del contenedor; el respaldo diario se prueba a mano.
        registro.add("tiqueo.respaldos.automatico", () -> "false");
        registro.add("tiqueo.respaldos.carpeta", RESPALDOS::toString);
        registro.add("tiqueo.respaldos.prefijo",
            () -> "docker,exec,-i,-e,PGPASSWORD," + POSTGRES.getContainerId());
        registro.add("tiqueo.respaldos.servidor", () -> "localhost");
        registro.add("tiqueo.respaldos.puerto", () -> "5432");
        // Nunca se abre un puerto hacia la red real desde las pruebas.
        registro.add("tiqueo.acceso.vigilar", () -> "false");
        registro.add("tiqueo.acceso.direccion", () -> "127.0.0.1");
        registro.add("tiqueo.impresion.token", () -> TOKEN_AGENTE.toString());
        registro.add("tiqueo.acceso.carpeta", () -> CERTIFICADOS.toString());
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected RelojPrueba reloj;

    /** Conexión como dueño del esquema, solo para limpiar datos entre pruebas. */
    protected static JdbcClient comoDueno() {
        return JdbcClient.create(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), "tiqueo_owner", "owner_test"));
    }

    @Autowired
    private LimiteIntentosLogin limiteIntentos;

    @BeforeEach
    void limpiarYReiniciarReloj() {
        reloj.fijar(INICIO);
        limiteIntentos.reiniciar();
        JdbcClient dueno = comoDueno();
        dueno.sql("DELETE FROM auditoria").update();
        dueno.sql("DELETE FROM trabajos_impresion").update();
        dueno.sql("DELETE FROM ganadores").update();
        dueno.sql("DELETE FROM anulaciones").update();
        dueno.sql("DELETE FROM boletas").update();
        dueno.sql("DELETE FROM entregas").update();
        dueno.sql("DELETE FROM claves_firma").update();
        dueno.sql("DELETE FROM premios").update();
        dueno.sql("DELETE FROM rifas").update();
        dueno.sql("DELETE FROM clientes").update();
        dueno.sql("DELETE FROM importaciones").update();
        dueno.sql("DELETE FROM configuracion").update();
        dueno.sql("INSERT INTO configuracion (clave, valor_texto) VALUES ('nombre_visible', 'Tiqueo'), "
            + "('mensaje_agradecimiento', '¡Gracias por participar!'), ('confirmar_cantidad_mayor_a', '20')").update();
        dueno.sql("DELETE FROM usuarios").update();
    }

    // ───────────── apoyo compartido ─────────────

    public static final String PASSWORD_ADMIN = "clave-segura-1";

    /** Crea el administrador inicial (usuario "admin") y devuelve su sesión. */
    protected MockHttpSession crearAdmin() throws Exception {
        MvcResult resultado = mvc.perform(post("/api/auth/configuracion-inicial").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"usuario":"admin","nombreCompleto":"Administradora de Prueba","password":"%s"}"""
                    .formatted(PASSWORD_ADMIN)))
            .andExpect(status().isCreated()).andReturn();
        return sesionDe(resultado);
    }

    /** Contraseña temporal que el administrador asigna a {@code usuario} en las pruebas. */
    protected static String temporalDe(String usuario) {
        return "Prov-" + new StringBuilder(usuario).reverse() + "-47";
    }

    /** Contraseña que el usuario elige al cambiar la temporal en {@link #crearUsuario}. */
    protected static String definitivaDe(String usuario) {
        return "Defi-" + new StringBuilder(usuario).reverse() + "-83";
    }

    /** El administrador crea un usuario con contraseña temporal; devuelve la sesión del nuevo usuario. */
    protected MockHttpSession crearUsuarioSinCambiarPassword(MockHttpSession admin, String usuario, String rol)
            throws Exception {
        mvc.perform(post("/api/usuarios").session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"usuario":"%s","nombreCompleto":"Usuario %s","rol":"%s","passwordTemporal":"%s"}"""
                    .formatted(usuario, usuario, rol, temporalDe(usuario))))
            .andExpect(status().isCreated());
        return sesionDe(mvc.perform(login(usuario, temporalDe(usuario))).andExpect(status().isOk()).andReturn());
    }

    /**
     * Como {@link #crearUsuarioSinCambiarPassword}, y además el usuario cambia la contraseña temporal por
     * {@link #definitivaDe}, de modo que la sesión devuelta puede usar toda la API de su rol.
     */
    protected MockHttpSession crearUsuario(MockHttpSession admin, String usuario, String rol) throws Exception {
        MockHttpSession sesion = crearUsuarioSinCambiarPassword(admin, usuario, rol);
        mvc.perform(post("/api/auth/cambiar-password").session(sesion).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"actual":"%s","nueva":"%s"}""".formatted(temporalDe(usuario), definitivaDe(usuario))))
            .andExpect(status().isNoContent());
        return sesion;
    }

    protected static RequestBuilder login(String usuario, String password) {
        return post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"usuario\":\"" + usuario + "\",\"password\":\"" + password + "\"}");
    }

    protected static MockHttpSession sesionDe(MvcResult resultado) {
        return (MockHttpSession) resultado.getRequest().getSession(false);
    }

    /** Acciones de la auditoría en orden. */
    protected static List<String> acciones() {
        return comoDueno().sql("SELECT accion FROM auditoria ORDER BY id").query(String.class).list();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ConfigPrueba {

        @Bean
        @Primary
        RelojPrueba relojPrueba() {
            return new RelojPrueba(INICIO);
        }

        @Bean
        @Primary
        UsbPrueba usbPrueba() {
            return new UsbPrueba();
        }

        @Bean
        @Primary
        RedPrueba redPrueba() {
            return new RedPrueba();
        }
    }
}
