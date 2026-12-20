package com.tiqueo.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;

import com.tiqueo.soporte.PruebaIntegracion;

import jakarta.servlet.http.Cookie;

/**
 * Sesión, primer administrador, bloqueo y CSRF (RF-SEG-01, 02, 06; D-33).
 * Reglas críticas C-18 (seguridad de la sesión) y parte de C-17 (08_PLAN_PRUEBAS §4).
 */
class AutenticacionApiTest extends PruebaIntegracion {

    private static final String ADMIN_JSON = """
        {"usuario":"Admin","nombreCompleto":"Administradora de Prueba","password":"clave-segura-1"}""";

    @Test
    void sinUsuariosPideConfiguracionInicialYEntregaCookieCsrf() throws Exception {
        mvc.perform(get("/api/auth/estado"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.requiereConfiguracionInicial").value(true))
            .andExpect(cookie().exists("XSRF-TOKEN"))
            .andExpect(cookie().httpOnly("XSRF-TOKEN", false))
            .andExpect(cookie().sameSite("XSRF-TOKEN", "Strict"));
    }

    @Test
    void creaElAdministradorInicialUnaSolaVezYDejaLaSesionIniciada() throws Exception {
        MvcResult resultado = mvc.perform(post("/api/auth/configuracion-inicial").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(ADMIN_JSON))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.usuario").value("admin"))
            .andExpect(jsonPath("$.rol").value("ADM"))
            .andReturn();

        mvc.perform(get("/api/auth/yo").session(sesionDe(resultado)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nombreCompleto").value("Administradora de Prueba"));

        mvc.perform(post("/api/auth/configuracion-inicial").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(ADMIN_JSON))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("YA_CONFIGURADO"));

        mvc.perform(get("/api/auth/estado"))
            .andExpect(jsonPath("$.requiereConfiguracionInicial").value(false));
        assertThat(acciones()).contains("USUARIO_CREADO");
    }

    @Test
    void rechazaContrasenaInicialDebilYUsuarioInvalido() throws Exception {
        mvc.perform(post("/api/auth/configuracion-inicial").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"usuario":"admin","nombreCompleto":"Admin","password":"corta"}"""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.codigo").value("PASSWORD_DEBIL"));

        mvc.perform(post("/api/auth/configuracion-inicial").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"usuario":"con espacios","nombreCompleto":"Admin","password":"clave-segura-1"}"""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.codigo").value("VALIDACION"))
            .andExpect(jsonPath("$.errores[0].campo").value("usuario"));
    }

    @Test
    void sinSesionResponde401EnJson() throws Exception {
        mvc.perform(get("/api/auth/yo"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }

    @Test
    void sinTokenCsrfRechazaLaPeticion() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"usuario":"admin","password":"clave-segura-1"}"""))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value("CSRF_INVALIDO"));
    }

    @Test
    void aceptaElTokenCsrfComoLoEnviaAngular() throws Exception {
        crearAdmin();
        Cookie xsrf = mvc.perform(get("/api/auth/estado")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();

        mvc.perform(post("/api/auth/login").cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"usuario":"admin","password":"clave-segura-1"}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.usuario").value("admin"));
    }

    @Test
    void loginCorrectoEIncorrecto() throws Exception {
        crearAdmin();
        mvc.perform(login("ADMIN ", "clave-segura-1")).andExpect(status().isOk());
        mvc.perform(login("admin", "equivocada"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"))
            .andExpect(jsonPath("$.intentosRestantes").value(4));
        mvc.perform(login("nadie", "equivocada"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
        assertThat(acciones()).contains("LOGIN_OK", "LOGIN_FALLIDO");
    }

    @Test
    void bloqueaCincoMinutosTrasCincoIntentosFallidos() throws Exception {
        crearAdmin();
        for (int i = 0; i < 4; i++) {
            mvc.perform(login("admin", "equivocada")).andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
        }
        mvc.perform(login("admin", "equivocada"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("USUARIO_BLOQUEADO"))
            .andExpect(jsonPath("$.minutosRestantes").value(5));

        // Bloqueado: ni la contraseña correcta entra
        mvc.perform(login("admin", "clave-segura-1")).andExpect(jsonPath("$.codigo").value("USUARIO_BLOQUEADO"));

        reloj.adelantar(Duration.ofMinutes(5).plusSeconds(1));
        mvc.perform(login("admin", "clave-segura-1")).andExpect(status().isOk());
        assertThat(acciones()).contains("USUARIO_BLOQUEADO");
    }

    @Test
    void laSesionVenceALasOchoHorasAunqueHayaActividad() throws Exception {
        MockHttpSession sesion = crearAdmin();
        reloj.adelantar(Duration.ofHours(7).plusMinutes(59));
        mvc.perform(get("/api/auth/yo").session(sesion)).andExpect(status().isOk());

        reloj.adelantar(Duration.ofMinutes(2));
        mvc.perform(get("/api/auth/yo").session(sesion))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }

    @Test
    void cerrarSesion() throws Exception {
        MockHttpSession sesion = crearAdmin();
        mvc.perform(post("/api/auth/logout").with(csrf()).session(sesion)).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/yo").session(sesion)).andExpect(status().isUnauthorized());
        assertThat(acciones()).contains("LOGOUT");
    }

    @Test
    void cambiarContrasena() throws Exception {
        MockHttpSession sesion = crearAdmin();
        mvc.perform(post("/api/auth/cambiar-password").with(csrf()).session(sesion)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"actual":"clave-segura-1","nueva":"clave-segura-1"}"""))
            .andExpect(jsonPath("$.codigo").value("PASSWORD_REPETIDA"));
        mvc.perform(post("/api/auth/cambiar-password").with(csrf()).session(sesion)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"actual":"clave-segura-1","nueva":"otra-clave-2"}"""))
            .andExpect(status().isNoContent());

        mvc.perform(login("admin", "clave-segura-1")).andExpect(status().isUnauthorized());
        mvc.perform(login("admin", "otra-clave-2")).andExpect(status().isOk());
    }

    @Test
    void desbloquearPantallaConLaContrasena() throws Exception {
        MockHttpSession sesion = crearAdmin();
        mvc.perform(post("/api/auth/desbloquear").with(csrf()).session(sesion)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"password":"equivocada"}"""))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
        mvc.perform(post("/api/auth/desbloquear").with(csrf()).session(sesion)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"password":"clave-segura-1"}"""))
            .andExpect(status().isNoContent());
    }

    @Test
    void desbloqueoFallidoCincoVecesCierraLaSesion() throws Exception {
        MockHttpSession sesion = crearAdmin();
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/desbloquear").with(csrf()).session(sesion)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"password":"equivocada"}"""));
        }
        mvc.perform(get("/api/auth/yo").session(sesion)).andExpect(status().isUnauthorized());
    }

    // ───────────── apoyo ─────────────

    private MockHttpSession crearAdmin() throws Exception {
        MvcResult resultado = mvc.perform(post("/api/auth/configuracion-inicial").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(ADMIN_JSON))
            .andExpect(status().isCreated()).andReturn();
        return sesionDe(resultado);
    }

    private static org.springframework.test.web.servlet.RequestBuilder login(String usuario, String password) {
        return post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"usuario\":\"" + usuario + "\",\"password\":\"" + password + "\"}");
    }

    private static MockHttpSession sesionDe(MvcResult resultado) {
        return (MockHttpSession) resultado.getRequest().getSession(false);
    }

    private static List<String> acciones() {
        return comoDueno().sql("SELECT accion FROM auditoria ORDER BY id").query(String.class).list();
    }
}
