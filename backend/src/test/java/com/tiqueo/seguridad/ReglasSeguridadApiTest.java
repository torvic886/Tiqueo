package com.tiqueo.seguridad;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.tiqueo.soporte.PruebaIntegracion;

/** Reglas de seguridad pedidas para Tiqueo (D-42). */
class ReglasSeguridadApiTest extends PruebaIntegracion {

    private MockHttpSession admin;

    @BeforeEach
    void crearAdministrador() throws Exception {
        admin = crearAdmin();
    }

    @Test
    void laContrasenaTemporalSirveParaUnSoloIngreso() throws Exception {
        crearUsuarioSinCambiarPassword(admin, "operador1", "OPE");

        mvc.perform(login("operador1", temporalDe("operador1"))).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("PASSWORD_TEMPORAL_VENCIDA"));
        assertThat(acciones()).contains("LOGIN_FALLIDO");
    }

    @Test
    void laContrasenaTemporalVenceALosTreintaMinutos() throws Exception {
        mvc.perform(post("/api/usuarios").session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"usuario":"operador1","nombreCompleto":"Operador","rol":"OPE","passwordTemporal":"%s"}"""
                    .formatted(temporalDe("operador1"))))
            .andExpect(status().isCreated());

        reloj.adelantar(Duration.ofMinutes(31));

        mvc.perform(login("operador1", temporalDe("operador1"))).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("PASSWORD_TEMPORAL_VENCIDA"));
    }

    @Test
    void conContrasenaTemporalElServidorSoloPermiteCambiarlaOSalir() throws Exception {
        MockHttpSession operador = crearUsuarioSinCambiarPassword(admin, "operador1", "OPE");

        mvc.perform(get("/api/auth/yo").session(operador)).andExpect(status().isOk())
            .andExpect(jsonPath("$.debeCambiarPassword").value(true));
        mvc.perform(get("/api/clientes").session(operador)).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value("CAMBIO_PASSWORD_OBLIGATORIO"));

        cambiarPassword(operador, temporalDe("operador1"), definitivaDe("operador1"))
            .andExpect(status().isNoContent());
        mvc.perform(get("/api/clientes").session(operador)).andExpect(status().isOk());
    }

    @Test
    void rechazaContrasenasComunesFiltradasOConElUsuario() throws Exception {
        for (String debil : new String[] {"password123", "Colombia2026", "p@ssw0rd!", "12345678", "qwertyuiop",
                                          "aaaaaaaa", "Tiqueo2026"}) {
            cambiarPassword(admin, PASSWORD_ADMIN, debil).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PASSWORD_COMUN"));
        }
        cambiarPassword(admin, PASSWORD_ADMIN, "mi-admin-del-local").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.codigo").value("PASSWORD_CON_USUARIO"));
        cambiarPassword(admin, PASSWORD_ADMIN, "corta").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.codigo").value("PASSWORD_DEBIL"));
        cambiarPassword(admin, PASSWORD_ADMIN, "Girasol-Verde-73").andExpect(status().isNoContent());
    }

    @Test
    void limitaLosIntentosFallidosPorDireccionIp() throws Exception {
        for (int i = 0; i < 20; i++) {
            mvc.perform(login("desconocido" + i, "equivocada")).andExpect(status().isUnauthorized());
        }
        // Ni siquiera con la contraseña correcta: la dirección agotó sus intentos.
        mvc.perform(login("admin", PASSWORD_ADMIN)).andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.codigo").value("DEMASIADOS_INTENTOS"));

        reloj.adelantar(Duration.ofMinutes(16));
        mvc.perform(login("admin", PASSWORD_ADMIN)).andExpect(status().isOk());
    }

    @Test
    void cerrarSesionInvalidaLaSesionYBorraLaCookie() throws Exception {
        mvc.perform(post("/api/auth/logout").session(admin).with(csrf())).andExpect(status().isNoContent())
            .andExpect(cookie().maxAge("TIQUEO_SESION", 0));
        assertThat(admin.isInvalid()).isTrue();
    }

    @Test
    void elRolSeValidaEnElServidor() throws Exception {
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        mvc.perform(get("/api/usuarios").session(operador)).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        mvc.perform(post("/api/usuarios").session(operador).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"usuario":"otro","nombreCompleto":"Otro","rol":"ADM","passwordTemporal":"Prov-xyz-47"}"""))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/clientes").session(operador)).andExpect(status().isOk());
    }

    private ResultActions cambiarPassword(MockHttpSession sesion, String actual, String nueva) throws Exception {
        return mvc.perform(post("/api/auth/cambiar-password").session(sesion).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("""
                {"actual":"%s","nueva":"%s"}""".formatted(actual, nueva)));
    }
}
