package com.tiqueo.sorteo;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tiqueo.soporte.PruebaIntegracion;

import tools.jackson.databind.json.JsonMapper;

/** F8 · Sorteo, ganadores, acta y verificación (RF-GAN, RN-GAN, RN-ANU-02). Datos sintéticos. */
class SorteoApiTest extends PruebaIntegracion {

    @Autowired
    private JsonMapper json;

    private MockHttpSession admin;
    private long rifa;
    private long televisor;
    private long celular;
    private long juan;
    private long entregaTelevisor;
    private long entregaCelular;

    /** Boletas 1 a 3: Juan, televisor. Boletas 4 y 5: Juan, celular. La rifa queda cerrada. */
    @BeforeEach
    void rifaCerradaConBoletas() throws Exception {
        admin = crearAdmin();
        juan = id(enviar(admin, "/api/clientes", Map.of("cedula", "1098765432", "nombres", "Juan", "apellidos",
            "Muñoz Peña", "telefono", "3001234567", "autorizaDatos", true)));
        rifa = rifa("Rifa de prueba");
        televisor = premio(rifa, "Televisor");
        celular = premio(rifa, "Celular");
        estado(rifa, "ACTIVA").andExpect(status().isOk());
        entregaTelevisor = entregar(rifa, televisor, 3);
        entregaCelular = entregar(rifa, celular, 2);
        estado(rifa, "CERRADA").andExpect(status().isOk());
    }

    @Test
    void unSorteoCompletoRegistraGanadoresYDejaLaRifaSorteada() throws Exception {
        validar(televisor, qr(entregaCelular, 4)).andExpect(jsonPath("$.motivo").value("OTRO_PREMIO"))
            .andExpect(jsonPath("$.mensaje").value("Esta boleta es del premio «Celular»: devuélvala a la urna."));
        validar(televisor, qr(entregaTelevisor, 2)).andExpect(jsonPath("$.motivo").value("VALIDA"))
            .andExpect(jsonPath("$.conQr").value(true))
            .andExpect(jsonPath("$.boleta.cliente").value("Juan Muñoz Peña"));
        // Validar no registra a nadie.
        sorteo().andExpect(jsonPath("$.premios[0].ganador").doesNotExist());

        ganador(televisor, qr(entregaTelevisor, 2)).andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("CERRADA"))
            .andExpect(jsonPath("$.premios[0].ganador.numero").value(2))
            .andExpect(jsonPath("$.premios[0].ganador.verificadoQr").value(true));
        mvc.perform(get("/api/rifas/" + rifa + "/acta.pdf").session(admin)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("SORTEO_SIN_TERMINAR"));
        // RN-GAN-04: el mismo cliente puede ganar otro premio. Esta vez se digita el número.
        ganador(celular, "000005").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("SORTEADA"))
            .andExpect(jsonPath("$.premios[1].ganador.verificadoQr").value(false))
            .andExpect(jsonPath("$.eventos", hasSize(3)));
        assertThat(acciones()).contains("SORTEO_BOLETA_DEVUELTA", "GANADOR_REGISTRADO", "RIFA_SORTEADA");
        validar(celular, "4").andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("RIFA_NO_CERRADA"));

        byte[] pdf = mvc.perform(get("/api/rifas/" + rifa + "/acta.pdf").session(admin)).andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_PDF)).andReturn().getResponse().getContentAsByteArray();
        try (PdfReader lector = new PdfReader(pdf)) {
            String texto = new PdfTextExtractor(lector).getTextFromPage(1);
            assertThat(texto).contains("Rifa de prueba", "Televisor", "000002", "Juan Muñoz Peña", "1098765432",
                "000005", "Número digitado", "000004", "Devuelta a la urna", "Premio distinto");
        }
    }

    @Test
    void rechazaBoletasFalsasAnuladasSuperadasInexistentesYDeOtraRifa() throws Exception {
        String buena = qr(entregaTelevisor, 1);
        validar(televisor, buena.replace("|n=1|", "|n=2|")).andExpect(jsonPath("$.motivo").value("FIRMA_INVALIDA"))
            .andExpect(jsonPath("$.boleta").doesNotExist());
        validar(televisor, "https://ejemplo.test/boleta").andExpect(jsonPath("$.motivo").value("NO_ES_TIQUEO"));
        validar(televisor, "999").andExpect(jsonPath("$.motivo").value("NO_EXISTE"));
        validar(televisor, " ").andExpect(status().isBadRequest());

        anular(1).andExpect(status().isOk());
        validar(televisor, buena).andExpect(jsonPath("$.motivo").value("ANULADA"));
        ganador(televisor, buena).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("BOLETA_NO_GANADORA"));

        // C-06: después de reimprimir, solo vale la copia 2.
        String copia1 = qr(entregaTelevisor, 2);
        comoDueno().sql("UPDATE boletas SET copia_actual = 2 WHERE rifa_id = ? AND numero = 2").param(rifa).update();
        validar(televisor, copia1).andExpect(jsonPath("$.motivo").value("COPIA_SUPERADA"))
            .andExpect(jsonPath("$.mensaje", containsString("la válida es la copia 2")));
        validar(televisor, qr(entregaTelevisor, 2)).andExpect(jsonPath("$.motivo").value("VALIDA"));

        long otra = rifa("Otra rifa");
        long moto = premio(otra, "Moto");
        estado(otra, "ACTIVA").andExpect(status().isOk());
        String ajena = qr(entregar(otra, moto, 1), 1);
        validar(televisor, ajena).andExpect(jsonPath("$.motivo").value("OTRA_RIFA"));
        // Con la rifa activa no se sortea (RN-GAN-05).
        enviar(admin, "/api/rifas/" + otra + "/sorteo/validar", Map.of("premioId", moto, "lectura", ajena))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("RIFA_NO_CERRADA"));

        sorteo().andExpect(jsonPath("$.eventos[?(@.accion == 'SORTEO_BOLETA_RECHAZADA')]", hasSize(6)))
            .andExpect(jsonPath("$.eventos[*].motivo", hasItem("Copia superada")));
        assertThat(acciones()).doesNotContain("GANADOR_REGISTRADO");
    }

    @Test
    void unPremioTieneUnSoloGanadorAunqueSeRegistrenALaVez() throws Exception {
        List<Integer> estados = aLaVez(
            () -> ganador(televisor, "1").andReturn().getResponse().getStatus(),
            () -> ganador(televisor, "2").andReturn().getResponse().getStatus(),
            () -> ganador(televisor, "3").andReturn().getResponse().getStatus(),
            () -> ganador(televisor, "1").andReturn().getResponse().getStatus());
        assertThat(estados).containsOnlyOnce(200).filteredOn(e -> e == 409).hasSize(3);
        assertThat(contar("SELECT count(*) FROM ganadores")).isEqualTo(1);
        validar(televisor, "2").andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("PREMIO_CON_GANADOR"));
    }

    @Test
    void unaBoletaNoPuedeQuedarGanadoraYAnulada() throws Exception {
        List<Integer> estados = aLaVez(
            () -> ganador(televisor, "1").andReturn().getResponse().getStatus(),
            () -> anular(1).andReturn().getResponse().getStatus());
        assertThat(estados).containsExactlyInAnyOrder(200, 409);
        assertThat(contar("SELECT count(*) FROM ganadores g JOIN anulaciones a ON a.boleta_id = g.boleta_id")).isZero();

        ganador(celular, "4").andExpect(status().isOk());
        anular(4).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("BOLETA_GANADORA"));
        mvc.perform(get("/api/boletas/" + boleta(4)).session(admin)).andExpect(jsonPath("$.ganadora").value(true));
    }

    @Test
    void conUnGanadorLaRifaNoSeReabre() throws Exception {
        ganador(televisor, "1").andExpect(status().isOk());
        mvc.perform(get("/api/rifas/" + rifa).session(admin))
            .andExpect(jsonPath("$.transiciones", not(hasItem("ACTIVA"))));
        estado(rifa, "ACTIVA").andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("RIFA_CON_GANADORES"));
    }

    @Test
    void unPremioSinBoletasNoImpideTerminarElSorteo() throws Exception {
        anular(4).andExpect(status().isOk());
        anular(5).andExpect(status().isOk());
        ganador(televisor, "3").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("SORTEADA"));
        mvc.perform(get("/api/rifas/" + rifa + "/acta.pdf").session(admin)).andExpect(status().isOk());
    }

    @Test
    void laBaseDeDatosImpideGanarOtroPremioYModificarGanadores() {
        assertThatThrownBy(() -> comoDueno().sql("""
                INSERT INTO ganadores (rifa_id, premio_id, boleta_id, cliente_id, numero_copia, verificado_qr, usuario_id)
                SELECT rifa_id, ?, id, cliente_id, 1, true, (SELECT min(id) FROM usuarios) FROM boletas
                 WHERE rifa_id = ? AND numero = 1""").param(celular).param(rifa).update())
            .hasMessageContaining("fk_ganadores_boleta");
        assertThat(comoDueno().sql("""
                SELECT has_table_privilege('tiqueo_app', 'ganadores', 'UPDATE')
                    OR has_table_privilege('tiqueo_app', 'ganadores', 'DELETE')""").query(Boolean.class).single())
            .isFalse();
    }

    @Test
    void elOperadorVerificaBoletasPeroNoSortea() throws Exception {
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        String ruta = "/api/rifas/" + rifa;
        mvc.perform(get(ruta + "/sorteo").session(operador)).andExpect(status().isForbidden());
        mvc.perform(get(ruta + "/acta.pdf").session(operador)).andExpect(status().isForbidden());
        Map<String, Object> cuerpo = Map.of("premioId", televisor, "lectura", "1");
        enviar(operador, ruta + "/sorteo/validar", cuerpo).andExpect(status().isForbidden());
        enviar(operador, ruta + "/sorteo/ganadores", cuerpo).andExpect(status().isForbidden());

        String buena = qr(entregaTelevisor, 1);
        verificar(operador, buena).andExpect(status().isOk()).andExpect(jsonPath("$.motivo").value("VALIDA"))
            .andExpect(jsonPath("$.boleta.premio").value("Televisor"));
        verificar(operador, buena.replace("1098765432", "52123456"))
            .andExpect(jsonPath("$.motivo").value("FIRMA_INVALIDA")).andExpect(jsonPath("$.boleta").doesNotExist());
        // Con el número solo no se comprueba nada, y permitiría consultar datos de cualquier participante.
        verificar(operador, "1").andExpect(status().isBadRequest());
        assertThat(acciones()).contains("BOLETA_VERIFICADA");
        assertThat(contar("SELECT count(*) FROM ganadores")).isZero();
    }

    // ───────────── apoyo ─────────────

    private ResultActions sorteo() throws Exception {
        return mvc.perform(get("/api/rifas/" + rifa + "/sorteo").session(admin)).andExpect(status().isOk());
    }

    private ResultActions validar(long premio, String lectura) throws Exception {
        return enviar(admin, "/api/rifas/" + rifa + "/sorteo/validar", Map.of("premioId", premio, "lectura", lectura));
    }

    private ResultActions ganador(long premio, String lectura) throws Exception {
        return enviar(admin, "/api/rifas/" + rifa + "/sorteo/ganadores", Map.of("premioId", premio, "lectura", lectura));
    }

    private ResultActions verificar(MockHttpSession sesion, String qr) throws Exception {
        return enviar(sesion, "/api/boletas/verificar", Map.of("qr", qr));
    }

    private ResultActions anular(int numero) throws Exception {
        return enviar(admin, "/api/boletas/" + boleta(numero) + "/anular", Map.of("motivo", "Prueba"));
    }

    /** QR vigente de una boleta, como lo imprimiría el agente. */
    private String qr(long entrega, int numero) throws Exception {
        String detalle = mvc.perform(get("/api/entregas/" + entrega).session(admin)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return JsonPath.<List<String>>read(detalle, "$.boletas[?(@.numero == " + numero + ")].qr").getFirst();
    }

    private long rifa(String nombre) throws Exception {
        return id(enviar(admin, "/api/rifas", Map.of("nombre", nombre, "fechaSorteo", "2027-01-30")));
    }

    private long premio(long rifaId, String nombre) throws Exception {
        enviar(admin, "/api/rifas/" + rifaId + "/premios", Map.of("nombre", nombre)).andExpect(status().isCreated());
        return comoDueno().sql("SELECT id FROM premios WHERE rifa_id = ? AND nombre = ?").param(rifaId).param(nombre)
            .query(Long.class).single();
    }

    private ResultActions estado(long rifaId, String nuevo) throws Exception {
        int version = comoDueno().sql("SELECT version FROM rifas WHERE id = ?").param(rifaId).query(Integer.class).single();
        return enviar(admin, "/api/rifas/" + rifaId + "/estado", Map.of("estado", nuevo, "version", version));
    }

    private long entregar(long rifaId, long premio, int cantidad) throws Exception {
        return id(enviar(admin, "/api/entregas",
            Map.of("rifaId", rifaId, "premioId", premio, "clienteId", juan, "cantidad", cantidad)));
    }

    private long boleta(int numero) {
        return comoDueno().sql("SELECT id FROM boletas WHERE rifa_id = ? AND numero = ?").param(rifa).param(numero)
            .query(Long.class).single();
    }

    private static long contar(String sql) {
        return comoDueno().sql(sql).query(Long.class).single();
    }

    @SafeVarargs
    private static List<Integer> aLaVez(Callable<Integer>... tareas) throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(tareas.length);
        try {
            List<Future<Integer>> respuestas = hilos.invokeAll(List.of(tareas));
            List<Integer> estados = new java.util.ArrayList<>();
            for (Future<Integer> r : respuestas) {
                estados.add(r.get());
            }
            return estados;
        } finally {
            hilos.shutdownNow();
        }
    }

    private static long id(ResultActions respuesta) throws Exception {
        String cuerpo = respuesta.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(cuerpo, "$.id").longValue();
    }

    private ResultActions enviar(MockHttpSession sesion, String ruta, Map<String, ?> cuerpo) throws Exception {
        return mvc.perform(post(ruta).session(sesion).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
    }
}
