package com.tiqueo.impresion;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.tiqueo.compartido.DatosRestaurados;
import com.tiqueo.firma.FirmaService;
import com.tiqueo.soporte.PruebaIntegracion;

/** F6 · Cola de impresión y API del agente (RF-PRN, RN-PRN, C-06 a C-08 y C-18). Datos sintéticos. */
class ImpresionApiTest extends PruebaIntegracion {

    @Autowired
    private FirmaService firma;
    @Autowired
    private ApplicationEventPublisher eventos;

    private MockHttpSession admin;
    private long rifa;
    private long premio;
    private long cliente;

    @BeforeEach
    void rifaActiva() throws Exception {
        admin = crearAdmin();
        rifa = id(enviar(admin, post("/api/rifas"), """
            {"nombre":"Rifa de prueba","fechaSorteo":"2027-01-30","autorizacion":"Res. 123"}"""), "$.id");
        premio = id(enviar(admin, post("/api/rifas/" + rifa + "/premios"), """
            {"nombre":"Televisor"}"""), "$.premios[0].id");
        cambiarEstado("ACTIVA");
        cliente = id(enviar(admin, post("/api/clientes"), """
            {"cedula":"1098765432","nombres":"José","apellidos":"Muñoz","telefono":"3001234567","autorizaDatos":true}"""), "$.id");
    }

    @Test
    void elAgenteRecibeLasBoletasEnOrdenYSusResultadosQuedanRegistrados() throws Exception {
        long entrega = entregar(admin, 3);

        tomar(2).andExpect(jsonPath("$[*].numero", contains("000001", "000002")))
            .andExpect(jsonPath("$[0].tipo").value("ORIGINAL")).andExpect(jsonPath("$[0].copia").value(1))
            .andExpect(jsonPath("$[0].encabezado").value("Tiqueo")).andExpect(jsonPath("$[0].premio").value("Televisor"))
            .andExpect(jsonPath("$[0].cliente").value("José Muñoz")).andExpect(jsonPath("$[0].cedula").value("1098765432"))
            .andExpect(jsonPath("$[0].fechaSorteo").value("2027-01-30"))
            .andExpect(jsonPath("$[0].autorizacion").value("Res. 123"))
            .andExpect(jsonPath("$[0].qr", startsWith("TQ1|r=" + rifa + "|n=1|")));
        List<Long> trabajos = trabajos();
        resultado(trabajos.get(0), true, null);
        resultado(trabajos.get(1), false, "Se atascó el papel");
        // Repetir un informe no cambia nada.
        resultado(trabajos.get(0), false, "tarde");

        mvc.perform(get("/api/entregas/" + entrega).session(admin))
            .andExpect(jsonPath("$.boletas[*].impresion", contains("IMPRESO", "FALLIDO", "PENDIENTE")));
        // Reintentar conserva el número y la copia (RF-PRN-04, C-07).
        enviar(admin, post("/api/impresion/trabajos/" + trabajos.get(1) + "/reintentar"), "{}").andExpect(status().isOk());
        tomar(10).andExpect(jsonPath("$[*].numero", contains("000002", "000003")))
            .andExpect(jsonPath("$[0].copia").value(1));
        assertThat(ultimoNumero()).isEqualTo(3);
        assertThat(comoDueno().sql("SELECT count(*) FROM boletas").query(Long.class).single()).isEqualTo(3);
        // Una impresa no se reintenta.
        enviar(admin, post("/api/impresion/trabajos/" + trabajos.get(0) + "/reintentar"), "{}")
            .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRABAJO_NO_REINTENTABLE"));
    }

    @Test
    void unTrabajoSinRespuestaVuelveALaColaAlMinuto() throws Exception {
        entregar(admin, 1);
        tomar(1).andExpect(jsonPath("$", hasSize(1)));
        reloj.adelantar(Duration.ofSeconds(59));
        tomar(1).andExpect(jsonPath("$", hasSize(0)));
        reloj.adelantar(Duration.ofSeconds(2));
        tomar(1).andExpect(jsonPath("$[0].numero").value("000001"));
    }

    @Test
    void dosAgentesALaVezNoTomanLaMismaBoleta() throws Exception {
        entregar(admin, 40);
        List<Number> todas = new ArrayList<>();
        try (ExecutorService hilos = Executors.newFixedThreadPool(8)) {
            List<Future<List<Number>>> lotes = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                lotes.add(hilos.submit(() -> JsonPath.<List<Number>>read(
                    tomar(5).andReturn().getResponse().getContentAsString(), "$[*].trabajoId")));
            }
            for (Future<List<Number>> lote : lotes) {
                todas.addAll(lote.get());
            }
        }
        // SKIP LOCKED: ninguna repetida; las que no alcanzó un lote siguen en la cola.
        assertThat(todas).doesNotHaveDuplicates();
        String resto = tomar(10).andReturn().getResponse().getContentAsString();
        while (!"[]".equals(resto)) {
            todas.addAll(JsonPath.<List<Number>>read(resto, "$[*].trabajoId"));
            resto = tomar(10).andReturn().getResponse().getContentAsString();
        }
        assertThat(todas).doesNotHaveDuplicates().hasSize(40);
    }

    @Test
    void reimprimirCreaOtraCopiaDelMismoNumeroYLaAnteriorDejaDeValer() throws Exception {
        long entrega = entregar(admin, 1);
        String qrOriginal = JsonPath.read(tomar(1).andReturn().getResponse().getContentAsString(), "$[0].qr");
        long boleta = boletas(entrega).getFirst();
        String datos = """
            {"motivo":"Atasco","retirada":true}""";
        enviar(admin, post("/api/boletas/" + boleta + "/reimprimir"), datos).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("BOLETA_EN_COLA"));
        resultado(trabajos().getFirst(), true, null);

        enviar(admin, post("/api/boletas/" + boleta + "/reimprimir"), """
            {"motivo":" ","retirada":false}""").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[*].campo", contains("motivo", "retirada")));
        enviar(admin, post("/api/boletas/" + boleta + "/reimprimir"), datos).andExpect(status().isOk())
            .andExpect(jsonPath("$.copia").value(2)).andExpect(jsonPath("$.trabajos", hasSize(2)))
            .andExpect(jsonPath("$.trabajos[1].motivo").value("Atasco"));

        String qrCopia = JsonPath.read(tomar(1).andExpect(jsonPath("$[0].tipo").value("REIMPRESION"))
            .andExpect(jsonPath("$[0].copia").value(2)).andExpect(jsonPath("$[0].numero").value("000001"))
            .andReturn().getResponse().getContentAsString(), "$[0].qr");
        assertThat(firma.verificar(qrCopia).valida()).isTrue();
        assertThat(qrCopia).contains("|cp=2|").isNotEqualTo(qrOriginal);
        verificar(qrOriginal).andExpect(content().string(containsString("COPIA_SUPERADA")));
        assertThat(ultimoNumero()).isEqualTo(1);
        assertThat(acciones()).contains("BOLETA_REIMPRESA");
    }

    @Test
    void unaBoletaAnuladaNoSaleNiSeReimprime() throws Exception {
        List<Long> boletas = boletas(entregar(admin, 2));
        enviar(admin, post("/api/boletas/" + boletas.getFirst() + "/anular"), """
            {"motivo":"Error"}""").andExpect(status().isOk())
            .andExpect(jsonPath("$.trabajos[0].estado").value("CANCELADO"));
        tomar(10).andExpect(jsonPath("$[*].numero", contains("000002")));
        enviar(admin, post("/api/boletas/" + boletas.getFirst() + "/reimprimir"), """
            {"motivo":"Atasco","retirada":true}""").andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("BOLETA_YA_ANULADA"));
        enviar(admin, post("/api/impresion/trabajos/" + trabajos().getFirst() + "/reintentar"), "{}")
            .andExpect(status().isConflict());
    }

    @Test
    void conLaRifaTerminadaNoSeReimprime() throws Exception {
        long boleta = boletas(entregar(admin, 1)).getFirst();
        tomar(1);
        resultado(trabajos().getFirst(), true, null);
        comoDueno().sql("UPDATE rifas SET estado = 'SORTEADA' WHERE id = ?").param(rifa).update();
        enviar(admin, post("/api/boletas/" + boleta + "/reimprimir"), """
            {"motivo":"Atasco","retirada":true}""").andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("RIFA_TERMINADA"));
    }

    @Test
    void vaciarLaColaCancelaYDespuesSePuedeReintentar() throws Exception {
        entregar(admin, 2);
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        enviar(operador, post("/api/impresion/trabajos/vaciar"), "{}").andExpect(status().isForbidden());
        enviar(admin, post("/api/impresion/trabajos/vaciar"), "{}").andExpect(jsonPath("$.canceladas").value(2));
        tomar(10).andExpect(jsonPath("$", hasSize(0)));
        enviar(admin, post("/api/impresion/trabajos/" + trabajos().get(1) + "/reintentar"), "{}").andExpect(status().isOk());
        tomar(10).andExpect(jsonPath("$[*].numero", contains("000002")));
        assertThat(acciones()).contains("COLA_VACIADA", "IMPRESION_REINTENTADA");
    }

    @Test
    void trasRestaurarUnRespaldoNoSeImprimeSoloLoQueEstabaPendiente() throws Exception {
        entregar(admin, 2);
        comoDueno().sql("UPDATE estaciones_impresion SET token_hash = 'otro'").update();
        eventos.publishEvent(new DatosRestaurados());
        // El token del archivo vuelve a servir y nada sale por la impresora.
        tomar(10).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/impresion/trabajos").param("estado", "CANCELADO").session(admin))
            .andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.elementos[0].reintentable").value(true))
            .andExpect(jsonPath("$.elementos[0].error", containsString("respaldo")));
    }

    @Test
    void laBarraMuestraSiElAgenteYLaImpresoraEstanListos() throws Exception {
        reloj.adelantar(Duration.ofHours(1));
        entregar(admin, 1);
        estado("SIN_AGENTE").andExpect(jsonPath("$.enCola").value(1));
        latido("""
            {"version":"1","simulacion":false,"impresoras":["XP-N160II","PDF"],"problema":null}""");
        if (JsonPath.read(estadoActual(), "$.impresora").equals("")) {
            estado("SIN_ELEGIR");
        }
        enviar(admin, put("/api/impresion/ajustes"), """
            {"impresora":"Otra"}""").andExpect(status().isBadRequest());
        enviar(admin, put("/api/impresion/ajustes"), """
            {"impresora":"XP-N160II"}""").andExpect(status().isOk())
            .andExpect(jsonPath("$.disponibles", contains("XP-N160II", "PDF")));
        latido("""
            {"version":"1","simulacion":false,"impresoras":["XP-N160II"],"problema":null}""")
            .andExpect(jsonPath("$.impresora").value("XP-N160II"));
        estado("LISTA").andExpect(jsonPath("$.impresora").value("XP-N160II"));
        latido("""
            {"version":"1","simulacion":false,"impresoras":["XP-N160II"],"problema":"Sin papel"}""");
        estado("CON_PROBLEMA").andExpect(jsonPath("$.detalle").value("Sin papel"));
        reloj.adelantar(Duration.ofSeconds(16));
        estado("SIN_AGENTE");
    }

    @Test
    void elTokenSoloSirveParaElAgenteYLaSesionNoSirveEnLaApiDelAgente() throws Exception {
        mvc.perform(post("/api/agente/trabajos/tomar")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/agente/trabajos/tomar").header("Authorization", "Bearer falso"))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("AGENTE_NO_AUTORIZADO"));
        mvc.perform(post("/api/agente/trabajos/tomar").session(admin).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(conToken(get("/api/rifas"))).andExpect(status().isUnauthorized());

        String anterior = token();
        enviar(admin, post("/api/impresion/token"), "{}").andExpect(status().isNoContent());
        assertThat(token()).isNotEqualTo(anterior);
        mvc.perform(post("/api/agente/trabajos/tomar").header("Authorization", "Bearer " + anterior))
            .andExpect(status().isUnauthorized());
        tomar(1).andExpect(status().isOk());
        // El token no se guarda en claro.
        assertThat(comoDueno().sql("SELECT token_hash FROM estaciones_impresion").query(String.class).single())
            .doesNotContain(token());
    }

    @Test
    void laPruebaDeImpresoraNoConsumeNumerosYEsSoloDelAdministrador() throws Exception {
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        enviar(operador, post("/api/impresion/prueba"), "{}").andExpect(status().isForbidden());
        enviar(admin, post("/api/impresion/prueba"), "{}").andExpect(status().isCreated())
            .andExpect(jsonPath("$.tipo").value("PRUEBA"));
        String qr = JsonPath.read(tomar(1).andExpect(jsonPath("$[0].tipo").value("PRUEBA")).andReturn().getResponse()
            .getContentAsString(), "$[0].qr");
        assertThat(firma.verificar(qr).valida()).isFalse();
        assertThat(ultimoNumero()).isZero();
    }

    @Test
    void elOperadorSoloVeYReintentaLoSuyo() throws Exception {
        entregar(admin, 1);
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        entregar(operador, 1);
        tomar(10);
        List<Long> trabajos = trabajos();
        trabajos.forEach(t -> resultadoSinRevisar(t, false, "Sin papel"));
        mvc.perform(get("/api/impresion/trabajos").session(operador)).andExpect(jsonPath("$.total").value(1))
            .andExpect(jsonPath("$.elementos[0].numero").value(2));
        mvc.perform(get("/api/impresion/trabajos").param("q", "1098765432").session(admin))
            .andExpect(jsonPath("$.total").value(2));
        enviar(operador, post("/api/impresion/trabajos/" + trabajos.get(0) + "/reintentar"), "{}")
            .andExpect(status().isNotFound());
        enviar(operador, post("/api/impresion/trabajos/" + trabajos.get(1) + "/confirmar"), "{}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("IMPRESO"));
        mvc.perform(get("/api/impresion/estado").session(operador)).andExpect(jsonPath("$.fallidas").value(1));
    }

    // ───────────── apoyo ─────────────

    private static String token() {
        try {
            return Files.readString(TOKEN_AGENTE).strip();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static MockHttpServletRequestBuilder conToken(MockHttpServletRequestBuilder peticion) {
        return peticion.header("Authorization", "Bearer " + token());
    }

    private ResultActions tomar(int maximo) throws Exception {
        return mvc.perform(conToken(post("/api/agente/trabajos/tomar")).param("maximo", "" + maximo))
            .andExpect(status().isOk());
    }

    private ResultActions latido(String cuerpo) throws Exception {
        return mvc.perform(conToken(post("/api/agente/latido")).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
            .andExpect(status().isOk());
    }

    private void resultado(long trabajo, boolean impreso, String error) throws Exception {
        mvc.perform(conToken(post("/api/agente/trabajos/" + trabajo + "/resultado"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"impreso\":" + impreso + ",\"error\":" + (error == null ? "null" : "\"" + error + "\"") + "}"))
            .andExpect(status().isNoContent());
    }

    private void resultadoSinRevisar(long trabajo, boolean impreso, String error) {
        try {
            resultado(trabajo, impreso, error);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private ResultActions estado(String situacion) throws Exception {
        return mvc.perform(get("/api/impresion/estado").session(admin))
            .andExpect(jsonPath("$.situacion").value(situacion));
    }

    private String estadoActual() throws Exception {
        return mvc.perform(get("/api/impresion/estado").session(admin)).andReturn().getResponse().getContentAsString();
    }

    private ResultActions verificar(String qr) throws Exception {
        return enviar(admin, post("/api/boletas/verificar"), "{\"qr\":\"" + qr + "\"}").andExpect(status().isOk());
    }

    private static List<Long> trabajos() {
        return comoDueno().sql("SELECT id FROM trabajos_impresion ORDER BY id").query(Long.class).list();
    }

    private static List<Long> boletas(long entrega) {
        return comoDueno().sql("SELECT id FROM boletas WHERE entrega_id = ? ORDER BY numero").param(entrega)
            .query(Long.class).list();
    }

    private long ultimoNumero() {
        return comoDueno().sql("SELECT ultimo_numero FROM rifas WHERE id = ?").param(rifa).query(Long.class).single();
    }

    private long entregar(MockHttpSession sesion, int cantidad) throws Exception {
        return id(enviar(sesion, post("/api/entregas"), """
            {"rifaId":%d,"premioId":%d,"clienteId":%d,"cantidad":%d}""".formatted(rifa, premio, cliente, cantidad))
            .andExpect(status().isCreated()), "$.id");
    }

    private void cambiarEstado(String estado) throws Exception {
        int version = comoDueno().sql("SELECT version FROM rifas WHERE id = ?").param(rifa).query(Integer.class).single();
        enviar(admin, post("/api/rifas/" + rifa + "/estado"), """
            {"estado":"%s","version":%d}""".formatted(estado, version)).andExpect(status().isOk());
    }

    private ResultActions enviar(MockHttpSession sesion, MockHttpServletRequestBuilder peticion, String cuerpo)
            throws Exception {
        return mvc.perform(peticion.session(sesion).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private static long id(ResultActions resultado, String ruta) throws Exception {
        return JsonPath.<Number>read(resultado.andReturn().getResponse().getContentAsString(), ruta).longValue();
    }
}
