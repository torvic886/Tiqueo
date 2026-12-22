package com.tiqueo.entregas;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tiqueo.soporte.PruebaIntegracion;

/** F7 · Historial, anulaciones y auditoría (RF-HIS, RN-ANU, RF-CFG-06). Datos sintéticos. */
class HistorialApiTest extends PruebaIntegracion {

    private MockHttpSession admin;
    private MockHttpSession operador;
    private long rifa;
    private long televisor;
    private long celular;
    private long juan;
    private long maria;

    /** Números 1 y 2: Juan, televisor, entregados por el ADM. Número 3: María, celular, entregado por el OPE. */
    @BeforeEach
    void dosEntregas() throws Exception {
        admin = crearAdmin();
        operador = crearUsuario(admin, "operador1", "OPE");
        rifa = id(enviar(admin, "/api/rifas", "{\"nombre\":\"Rifa de prueba\",\"fechaSorteo\":\"2027-01-30\"}"));
        televisor = premio("Televisor");
        celular = premio("Celular");
        int version = comoDueno().sql("SELECT version FROM rifas WHERE id = ?").param(rifa).query(Integer.class).single();
        enviar(admin, "/api/rifas/" + rifa + "/estado", "{\"estado\":\"ACTIVA\",\"version\":" + version + "}")
            .andExpect(status().isOk());
        juan = cliente("1098765432", "Juan");
        maria = cliente("52123456", "María");
        entregar(admin, juan, televisor, 2);
        entregar(operador, maria, celular, 1);
    }

    @Test
    void filtraBoletasPorNumeroCedulaPremioClienteYFecha() throws Exception {
        consultar(admin, "").andExpect(jsonPath("$.elementos[*].numero", contains(3, 2, 1)))
            .andExpect(jsonPath("$.contadores.total").value(3))
            .andExpect(jsonPath("$.elementos[0].impresion").value("PENDIENTE"));
        consultar(admin, "q=000002").andExpect(jsonPath("$.elementos[*].numero", contains(2)));
        consultar(admin, "q=1.098.765.432").andExpect(jsonPath("$.elementos[*].numero", contains(2, 1)));
        consultar(admin, "premio=" + celular).andExpect(jsonPath("$.elementos[*].numero", contains(3)));
        consultar(admin, "cliente=" + juan).andExpect(jsonPath("$.elementos", hasSize(2)));
        consultar(admin, "tamano=1&pagina=1").andExpect(jsonPath("$.elementos[*].numero", contains(2)))
            .andExpect(jsonPath("$.totalElementos").value(3));

        LocalDate hoy = LocalDate.now(ZoneId.of("America/Bogota"));
        consultar(admin, "desde=" + hoy.minusDays(1) + "&hasta=" + hoy.plusDays(1))
            .andExpect(jsonPath("$.elementos", hasSize(3)));
        consultar(admin, "hasta=" + hoy.minusDays(2)).andExpect(jsonPath("$.elementos", hasSize(0)));
    }

    @Test
    void listaEntregasYEncuentraLaQueContieneUnNumero() throws Exception {
        mvc.perform(get("/api/entregas/historial?q=2&rifa=" + rifa).session(admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.elementos", hasSize(1)))
            .andExpect(jsonPath("$.elementos[0].numeroDesde").value(1))
            .andExpect(jsonPath("$.elementos[0].numeroHasta").value(2));
    }

    @Test
    void anularConservaLaBoletaConSuMotivoYNoReutilizaElNumero() throws Exception {
        long boleta = boleta(3);
        anular(admin, boleta, "  ").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[0].campo").value("motivo"));
        anular(admin, boleta, "Cédula  equivocada").andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("ANULADA"))
            .andExpect(jsonPath("$.anulacion.motivo").value("Cédula equivocada"))
            .andExpect(jsonPath("$.trabajos", hasSize(1)));
        anular(admin, boleta, "Otra vez").andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("BOLETA_YA_ANULADA"));

        consultar(admin, "estado=ANULADAS").andExpect(jsonPath("$.elementos[*].numero", contains(3)))
            .andExpect(jsonPath("$.contadores.emitidas").value(2))
            .andExpect(jsonPath("$.contadores.anuladas").value(1));
        mvc.perform(get("/api/entregas/conteo?cliente=" + maria + "&rifa=" + rifa).session(admin))
            .andExpect(jsonPath("$.enRifa").value(0));
        // RN-NUM-02: el siguiente número es 4, no 3.
        entregar(admin, maria, celular, 1).andExpect(jsonPath("$.numeroDesde").value(4));
        assertThat(acciones()).contains("BOLETA_ANULADA");
    }

    @Test
    void anulacionesSimultaneasSoloRegistranUna() throws Exception {
        long boleta = boleta(1);
        ExecutorService hilos = Executors.newFixedThreadPool(8);
        try {
            List<Future<Integer>> respuestas = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                respuestas.add(hilos.submit(() -> anular(admin, boleta, "Prueba").andReturn().getResponse().getStatus()));
            }
            List<Integer> estados = new ArrayList<>();
            for (Future<Integer> r : respuestas) {
                estados.add(r.get());
            }
            assertThat(estados).containsOnlyOnce(200).filteredOn(e -> e == 409).hasSize(7);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(comoDueno().sql("SELECT count(*) FROM anulaciones").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void elOperadorSoloVeLoSuyoYNoPuedeAnularNiVerLaAuditoria() throws Exception {
        // Aunque pida las de otro usuario o cliente, solo recibe las que él entregó.
        consultar(operador, "usuario=1").andExpect(jsonPath("$.elementos[*].numero", contains(3)))
            .andExpect(jsonPath("$.contadores.total").value(1));
        consultar(operador, "cliente=" + juan).andExpect(jsonPath("$.elementos", hasSize(0)));
        mvc.perform(get("/api/entregas/historial").session(operador)).andExpect(jsonPath("$.elementos", hasSize(1)));
        mvc.perform(get("/api/boletas/" + boleta(1)).session(operador)).andExpect(status().isNotFound());
        mvc.perform(get("/api/boletas/" + boleta(3)).session(operador)).andExpect(status().isOk());
        anular(operador, boleta(3), "Intento").andExpect(status().isForbidden());
        mvc.perform(get("/api/auditoria").session(operador)).andExpect(status().isForbidden());
    }

    @Test
    void laAuditoriaSeConsultaPorTipoYUsuario() throws Exception {
        anular(admin, boleta(2), "Boleta dañada").andExpect(status().isOk());
        mvc.perform(get("/api/auditoria?entidad=BOLETA").session(admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElementos").value(1))
            .andExpect(jsonPath("$.elementos[0].accion").value("BOLETA_ANULADA"))
            .andExpect(jsonPath("$.elementos[0].referencia").value("Boleta 000002"))
            .andExpect(jsonPath("$.elementos[0].detalle.motivo").value("Boleta dañada"));
        long operadorId = comoDueno().sql("SELECT id FROM usuarios WHERE usuario = 'operador1'").query(Long.class).single();
        mvc.perform(get("/api/auditoria?entidad=ENTREGA&usuario=" + operadorId).session(admin))
            .andExpect(jsonPath("$.elementos", hasSize(1)))
            .andExpect(jsonPath("$.elementos[0].referencia").value("María De Prueba"));
        mvc.perform(get("/api/auditoria?hasta=2020-01-01").session(admin))
            .andExpect(jsonPath("$.elementos", hasSize(0)));
    }

    // ───────────── apoyo ─────────────

    private ResultActions consultar(MockHttpSession sesion, String filtros) throws Exception {
        return mvc.perform(get("/api/boletas?" + filtros).session(sesion)).andExpect(status().isOk());
    }

    private ResultActions anular(MockHttpSession sesion, long boleta, String motivo) throws Exception {
        return enviar(sesion, "/api/boletas/" + boleta + "/anular", "{\"motivo\":\"" + motivo + "\"}");
    }

    private ResultActions entregar(MockHttpSession sesion, long cliente, long premio, int cantidad) throws Exception {
        return enviar(sesion, "/api/entregas", "{\"rifaId\":%d,\"premioId\":%d,\"clienteId\":%d,\"cantidad\":%d}"
            .formatted(rifa, premio, cliente, cantidad)).andExpect(status().isCreated());
    }

    private long boleta(int numero) {
        return comoDueno().sql("SELECT id FROM boletas WHERE rifa_id = ? AND numero = ?").param(rifa).param(numero)
            .query(Long.class).single();
    }

    private long cliente(String cedula, String nombres) throws Exception {
        return id(enviar(admin, "/api/clientes", """
            {"cedula":"%s","nombres":"%s","apellidos":"De Prueba","telefono":"3001234567","autorizaDatos":true}"""
            .formatted(cedula, nombres)));
    }

    private long premio(String nombre) throws Exception {
        enviar(admin, "/api/rifas/" + rifa + "/premios", "{\"nombre\":\"" + nombre + "\"}").andExpect(status().isCreated());
        return comoDueno().sql("SELECT id FROM premios WHERE rifa_id = ? AND nombre = ?").param(rifa).param(nombre)
            .query(Long.class).single();
    }

    private static long id(ResultActions respuesta) throws Exception {
        String json = respuesta.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(json, "$.id").longValue();
    }

    private ResultActions enviar(MockHttpSession sesion, String ruta, String cuerpo) throws Exception {
        return mvc.perform(post(ruta).session(sesion).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }
}
