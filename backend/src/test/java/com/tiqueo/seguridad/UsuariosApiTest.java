package com.tiqueo.seguridad;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;

import com.tiqueo.soporte.PruebaIntegracion;

/** Gestión de usuarios por el administrador (RF-SEG-03 y 04, D-15). */
class UsuariosApiTest extends PruebaIntegracion {

    private MockHttpSession admin;

    @BeforeEach
    void administrador() throws Exception {
        admin = crearAdmin();
    }

    @Test
    void creaUnOperadorQueDebeCambiarLaContrasenaTemporal() throws Exception {
        MockHttpSession operador = crearUsuarioSinCambiarPassword(admin, "Operador1", "OPE");

        mvc.perform(get("/api/auth/yo").session(operador))
            .andExpect(jsonPath("$.usuario").value("operador1"))
            .andExpect(jsonPath("$.rol").value("OPE"))
            .andExpect(jsonPath("$.debeCambiarPassword").value(true));
        mvc.perform(get("/api/usuarios").session(admin))
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].passwordHash").doesNotExist());
    }

    @Test
    void elOperadorNoAdministraUsuarios() throws Exception {
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        mvc.perform(get("/api/usuarios").session(operador)).andExpect(status().isForbidden());
        mvc.perform(post("/api/usuarios").session(operador).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"usuario":"intruso","nombreCompleto":"X","rol":"ADM","passwordTemporal":"clave-segura-9"}"""))
            .andExpect(status().isForbidden());
    }

    @Test
    void rechazaUsuarioDuplicadoYContrasenaTemporalCorta() throws Exception {
        crearUsuario(admin, "operador1", "OPE");
        nuevo("OPERADOR1", "clave-segura-9").andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("USUARIO_DUPLICADO"));
        nuevo("operador2", "corta").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.codigo").value("PASSWORD_DEBIL"));
    }

    @Test
    void desactivarCierraLaSesionDelUsuarioEnSuSiguientePeticion() throws Exception {
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        long id = idDe("operador1");

        editar(id, "Usuario operador1", "OPE", false, versionDe("operador1")).andExpect(status().isOk())
            .andExpect(jsonPath("$.activo").value(false));

        mvc.perform(get("/api/auth/yo").session(operador)).andExpect(status().isUnauthorized());
        mvc.perform(login("operador1", definitivaDe("operador1"))).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("USUARIO_INACTIVO"));
    }

    @Test
    void cambiarElRolSeAplicaEnLaSesionAbierta() throws Exception {
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        mvc.perform(get("/api/usuarios").session(operador)).andExpect(status().isForbidden());

        editar(idDe("operador1"), "Usuario operador1", "ADM", true, versionDe("operador1")).andExpect(status().isOk());

        mvc.perform(get("/api/usuarios").session(operador)).andExpect(status().isOk());
    }

    @Test
    void nadieSeQuitaASiMismoElRolNiSeQuedaTiqueoSinAdministrador() throws Exception {
        long idAdmin = idDe("admin");
        editar(idAdmin, "Administradora", "OPE", true, 0).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("NO_PUEDE_MODIFICARSE"));
        editar(idAdmin, "Administradora", "ADM", false, 0).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("NO_PUEDE_MODIFICARSE"));

        MockHttpSession segundo = crearUsuario(admin, "admin2", "ADM");
        editar(idAdmin, "Administradora", "ADM", true, 0).andExpect(status().isOk());
        mvc.perform(put("/api/usuarios/" + idAdmin).session(segundo).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"nombreCompleto":"Administradora","rol":"OPE","activo":true,"version":%d}"""
                    .formatted(versionDe("admin"))))
            .andExpect(status().isOk());
        // admin2 es ahora el único administrador activo y no puede quitarse el rol.
        mvc.perform(put("/api/usuarios/" + idDe("admin2")).session(segundo).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"nombreCompleto":"Usuario admin2","rol":"OPE","activo":true,"version":0}"""))
            .andExpect(status().isConflict());
    }

    @Test
    void restablecerLaContrasenaObligaACambiarlaYLevantaElBloqueo() throws Exception {
        crearUsuario(admin, "operador1", "OPE");
        for (int i = 0; i < 5; i++) {
            mvc.perform(login("operador1", "equivocada"));
        }
        mvc.perform(login("operador1", definitivaDe("operador1"))).andExpect(jsonPath("$.codigo").value("USUARIO_BLOQUEADO"));

        mvc.perform(post("/api/usuarios/" + idDe("operador1") + "/restablecer-password").session(admin).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"passwordTemporal\":\"nueva-temporal-1\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.debeCambiarPassword").value(true))
            .andExpect(jsonPath("$.bloqueado").value(false));

        mvc.perform(login("operador1", "nueva-temporal-1")).andExpect(status().isOk());
        assertThat(acciones()).contains("PASSWORD_RESTABLECIDA");
    }

    // ───────────── apoyo ─────────────

    private org.springframework.test.web.servlet.ResultActions nuevo(String usuario, String password)
            throws Exception {
        return mvc.perform(post("/api/usuarios").session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"usuario":"%s","nombreCompleto":"Otro","rol":"OPE","passwordTemporal":"%s"}"""
                .formatted(usuario, password)));
    }

    private org.springframework.test.web.servlet.ResultActions editar(long id, String nombre, String rol,
                                                                       boolean activo, int version) throws Exception {
        return mvc.perform(put("/api/usuarios/" + id).session(admin).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("""
                {"nombreCompleto":"%s","rol":"%s","activo":%s,"version":%d}"""
                .formatted(nombre, rol, activo, version)));
    }

    private static long idDe(String usuario) {
        return comoDueno().sql("SELECT id FROM usuarios WHERE usuario = :u").param("u", usuario)
            .query(Long.class).single();
    }

    private static int versionDe(String usuario) {
        return comoDueno().sql("SELECT version FROM usuarios WHERE usuario = :u").param("u", usuario)
            .query(Integer.class).single();
    }
}
