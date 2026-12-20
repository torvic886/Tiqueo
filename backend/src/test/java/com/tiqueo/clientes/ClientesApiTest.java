package com.tiqueo.clientes;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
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
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tiqueo.soporte.PruebaIntegracion;

/**
 * Clientes (RF-CLI-01 a 04, RN-CLI-01 a 05). Regla crítica C-13: la cédula es única y válida en el backend
 * y en la base de datos (08_PLAN_PRUEBAS §4). Datos sintéticos.
 */
class ClientesApiTest extends PruebaIntegracion {

    private MockHttpSession admin;
    private MockHttpSession operador;

    @BeforeEach
    void sesiones() throws Exception {
        admin = crearAdmin();
        operador = crearUsuario(admin, "operador1", "OPE");
    }

    @Test
    void registraNormalizandoCedulaNombresYTelefono() throws Exception {
        registrar(operador, "1.098.765-432", "  Juan   Carlos ", "Pérez  Rojas", "300 123-4567", true)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.cedula").value("1098765432"))
            .andExpect(jsonPath("$.nombres").value("Juan Carlos"))
            .andExpect(jsonPath("$.apellidos").value("Pérez Rojas"))
            .andExpect(jsonPath("$.telefono").value("3001234567"))
            .andExpect(jsonPath("$.activo").value(true))
            .andExpect(jsonPath("$.autorizaDatosEn").value(INICIO.toString()))
            .andExpect(jsonPath("$.creadoPorNombre").value("Usuario operador1"));
        assertThat(acciones()).contains("CLIENTE_CREADO");
    }

    @Test
    void rechazaCedulaYTelefonoInvalidosJuntoAlCampo() throws Exception {
        registrar(operador, "12a", "Ana", "", "123", false)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.codigo").value("VALIDACION"))
            .andExpect(jsonPath("$.errores[*].campo").value(contains("cedula", "apellidos", "telefono")));

        registrar(operador, "12345678901", "Ana", "Torres", "3001234567", false)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[0].campo").value("cedula"));
    }

    @Test
    void laCedulaEsUnicaYElErrorIndicaElClienteExistente() throws Exception {
        long id = id(registrar(operador, "52876410", "María", "Gómez", "3159876543", true));

        registrar(operador, "52.876.410", "Otra", "Persona", "3100000000", true)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CEDULA_DUPLICADA"))
            .andExpect(jsonPath("$.clienteId").value(id));
    }

    @Test
    void laBaseDeDatosTambienRechazaCedulasInvalidasYDuplicadas() {
        Long usuario = comoDueno().sql("SELECT id FROM usuarios WHERE usuario = 'admin'").query(Long.class).single();
        String insertar = "INSERT INTO clientes (cedula, nombres, apellidos, telefono, creado_por) "
            + "VALUES (:cedula, 'Ana', 'Torres', '3001234567', :usuario)";
        comoDueno().sql(insertar).param("cedula", "1020304050").param("usuario", usuario).update();

        assertThatThrownBy(() -> comoDueno().sql(insertar).param("cedula", "1020304050").param("usuario", usuario)
            .update()).hasMessageContaining("uq_clientes_cedula");
        assertThatThrownBy(() -> comoDueno().sql(insertar).param("cedula", "10.203").param("usuario", usuario)
            .update()).hasMessageContaining("ck_clientes_cedula");
        assertThatThrownBy(() -> comoDueno().sql(insertar).param("cedula", "123").param("usuario", usuario)
            .update()).hasMessageContaining("ck_clientes_cedula");
    }

    @Test
    void buscaPorCedulaExactaAunqueSeEscribaConPuntos() throws Exception {
        registrar(operador, "1098765432", "Juan", "Pérez", "3001234567", true);

        mvc.perform(get("/api/clientes/cedula/1.098.765.432").session(operador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nombres").value("Juan"));
        mvc.perform(get("/api/clientes/cedula/99999999").session(operador))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.codigo").value("CLIENTE_NO_ENCONTRADO"));
    }

    @Test
    void buscaPorCedulaParcialYNombreSinImportarTildesNiMayusculas() throws Exception {
        registrar(operador, "1098765432", "Juan", "Pérez Rojas", "3001234567", true);
        registrar(operador, "52876410", "María", "Gómez Salazar", "3159876543", false);
        registrar(operador, "79555123", "Pedro", "Castro", "3104449090", true);

        buscar("perez").andExpect(jsonPath("$.elementos[*].nombres").value(contains("Juan")));
        buscar("MARIA gomez").andExpect(jsonPath("$.elementos[*].nombres").value(contains("María")));
        buscar("8765").andExpect(jsonPath("$.elementos[*].nombres").value(contains("Juan")));
        buscar("").andExpect(jsonPath("$.totalElementos").value(3))
            .andExpect(jsonPath("$.elementos[*].apellidos").value(contains("Castro", "Gómez Salazar", "Pérez Rojas")))
            .andExpect(jsonPath("$.contadores.sinAutorizacion").value(1));
        mvc.perform(get("/api/clientes").param("filtro", "SIN_AUTORIZACION").session(operador))
            .andExpect(jsonPath("$.elementos", hasSize(1)));
        buscar("100%").andExpect(jsonPath("$.totalElementos").value(0));
    }

    @Test
    void elOperadorRegistraActivaYAutorizaPeroNoEditaNiDesactiva() throws Exception {
        long id = id(registrar(operador, "1020304050", "Ana", "Torres", "3205551122", false));

        mvc.perform(put("/api/clientes/" + id).session(operador).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(edicion("1020304050", "Ana María", "3205551122", 0)))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/clientes/" + id + "/desactivar").session(operador).with(csrf()))
            .andExpect(status().isForbidden());

        mvc.perform(post("/api/clientes/" + id + "/autorizacion-datos").session(operador).with(csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.autorizaDatosEn").value(INICIO.toString()));
        mvc.perform(post("/api/clientes/" + id + "/desactivar").session(admin).with(csrf()))
            .andExpect(jsonPath("$.activo").value(false));
        mvc.perform(post("/api/clientes/" + id + "/activar").session(operador).with(csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.activo").value(true));
        assertThat(acciones()).contains("CLIENTE_AUTORIZA_DATOS", "CLIENTE_DESACTIVADO", "CLIENTE_ACTIVADO");
    }

    @Test
    void elAdministradorEditaYLaAuditoriaGuardaLaCedulaAnterior() throws Exception {
        long id = id(registrar(operador, "1020304050", "Ana", "Torres", "3205551122", true));

        mvc.perform(put("/api/clientes/" + id).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(edicion("1020304051", "Ana María", "3205551122", 0)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cedula").value("1020304051"))
            .andExpect(jsonPath("$.version").value(1));

        String detalle = comoDueno().sql("SELECT detalle::text FROM auditoria WHERE accion = 'CLIENTE_EDITADO'")
            .query(String.class).single();
        assertThat(detalle).contains("\"cedulaAnterior\": \"1020304050\"", "\"cedulaNueva\": \"1020304051\"",
            "nombres").doesNotContain("Ana María");
    }

    @Test
    void unaEdicionConVersionVencidaSeRechaza() throws Exception {
        long id = id(registrar(operador, "1020304050", "Ana", "Torres", "3205551122", true));
        mvc.perform(put("/api/clientes/" + id).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(edicion("1020304050", "Ana María", "3205551122", 0))).andExpect(status().isOk());

        mvc.perform(put("/api/clientes/" + id).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(edicion("1020304050", "Ana Lucía", "3205551122", 0)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CONFLICTO_EDICION"));
    }

    @Test
    void editarHaciaUnaCedulaExistenteSeRechaza() throws Exception {
        registrar(operador, "1111111", "Uno", "Prueba", "3000000001", true);
        long id = id(registrar(operador, "2222222", "Dos", "Prueba", "3000000002", true));

        mvc.perform(put("/api/clientes/" + id).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(edicion("1111111", "Dos", "3000000002", 0)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CEDULA_DUPLICADA"));
    }

    @Test
    void sinSesionNoHayAccesoYUnFiltroInvalidoNoEsErrorInterno() throws Exception {
        mvc.perform(get("/api/clientes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/clientes").param("filtro", "OTRO").session(operador))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
    }

    // ───────────── apoyo ─────────────

    private ResultActions registrar(MockHttpSession sesion, String cedula, String nombres, String apellidos,
                                    String telefono, boolean autoriza) throws Exception {
        return mvc.perform(post("/api/clientes").session(sesion).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"cedula":"%s","nombres":"%s","apellidos":"%s","telefono":"%s","autorizaDatos":%s}"""
                .formatted(cedula, nombres, apellidos, telefono, autoriza)));
    }

    private ResultActions buscar(String texto) throws Exception {
        return mvc.perform(get("/api/clientes").param("q", texto).session(operador)).andExpect(status().isOk());
    }

    private static String edicion(String cedula, String nombres, String telefono, int version) {
        return """
            {"cedula":"%s","nombres":"%s","apellidos":"Torres","telefono":"%s","version":%d}"""
            .formatted(cedula, nombres, telefono, version);
    }

    private static long id(ResultActions resultado) throws Exception {
        String cuerpo = resultado.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(cuerpo, "$.id")).longValue();
    }
}
