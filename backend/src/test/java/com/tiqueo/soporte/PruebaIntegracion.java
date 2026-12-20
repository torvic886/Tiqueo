package com.tiqueo.soporte;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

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

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", () -> "tiqueo_app");
        registro.add("spring.datasource.password", () -> "app_test");
        registro.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registro.add("spring.flyway.user", () -> "tiqueo_owner");
        registro.add("spring.flyway.password", () -> "owner_test");
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected RelojPrueba reloj;

    /** Conexión como dueño del esquema, solo para limpiar datos entre pruebas. */
    protected static JdbcClient comoDueno() {
        return JdbcClient.create(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), "tiqueo_owner", "owner_test"));
    }

    @BeforeEach
    void limpiarYReiniciarReloj() {
        reloj.fijar(INICIO);
        JdbcClient dueno = comoDueno();
        dueno.sql("DELETE FROM auditoria").update();
        dueno.sql("UPDATE configuracion SET actualizado_por = NULL").update();
        dueno.sql("DELETE FROM usuarios").update();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ConfigPrueba {

        @Bean
        @Primary
        RelojPrueba relojPrueba() {
            return new RelojPrueba(INICIO);
        }
    }
}
