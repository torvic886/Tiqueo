package com.tiqueo.entregas;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tiqueo.firma.FirmaService;
import com.tiqueo.firma.FirmaService.Resultado;
import com.tiqueo.soporte.PruebaIntegracion;

/** F5 · Entregas de boletas (RF-GEN-07, RN-NUM, D-13). Datos sintéticos. */
class EntregasApiTest extends PruebaIntegracion {

    @Autowired
    private FirmaService firma;

    private MockHttpSession admin;
    private long rifa;
    private long televisor;
    private long celular;

    @BeforeEach
    void rifaActivaConDosPremios() throws Exception {
        admin = crearAdmin();
        rifa = id(post("/api/rifas"), """
            {"nombre":"Rifa de prueba","fechaSorteo":"2027-01-30"}""");
        televisor = premioNuevo("Televisor");
        celular = premioNuevo("Celular");
        cambiarEstado(rifa, "ACTIVA").andExpect(status().isOk());
    }

    @Test
    void asignaNumerosConsecutivosCompartidosPorLosPremiosYEncolaLaImpresion() throws Exception {
        long juan = cliente("1098765432", true);
        long maria = cliente("52123456", true);

        entregar(juan, televisor, 2).andExpect(status().isCreated())
            .andExpect(jsonPath("$.numeroDesde").value(1)).andExpect(jsonPath("$.numeroHasta").value(2))
            .andExpect(jsonPath("$.boletas[*].numero", contains(1, 2)))
            .andExpect(jsonPath("$.boletas[*].impresion", contains("PENDIENTE", "PENDIENTE")))
            .andExpect(jsonPath("$.boletas[0].qr", startsWith("TQ1|r=" + rifa + "|n=1|c=1098765432|nm=")));
        // D-28: una sola numeración por rifa aunque cambie el premio.
        entregar(maria, celular, 1).andExpect(status().isCreated()).andExpect(jsonPath("$.numeroDesde").value(3));
        entregar(juan, televisor, 1).andExpect(status().isCreated()).andExpect(jsonPath("$.numeroDesde").value(4));

        mvc.perform(get("/api/entregas/conteo").param("cliente", "" + juan).param("rifa", "" + rifa).session(admin))
            .andExpect(jsonPath("$.enRifa").value(3)).andExpect(jsonPath("$.total").value(3));
        mvc.perform(get("/api/entregas").param("rifa", "" + rifa).session(admin))
            .andExpect(jsonPath("$", hasSize(3))).andExpect(jsonPath("$[0].numeroDesde").value(4));

        assertThat(comoDueno().sql("SELECT count(*) FROM trabajos_impresion WHERE tipo = 'ORIGINAL' AND estado = 'PENDIENTE'")
            .query(Long.class).single()).isEqualTo(4);
        assertThat(acciones()).contains("ENTREGA_CREADA");
    }

    @Test
    void veinteEntregasSimultaneasNoRepitenNiDejanHuecos() throws Exception {
        long cliente = cliente("1000000001", true);
        int entregasSimultaneas = 20;
        ExecutorService hilos = Executors.newFixedThreadPool(entregasSimultaneas);
        try {
            List<Future<Integer>> resultados = new ArrayList<>();
            for (int i = 0; i < entregasSimultaneas; i++) {
                int cantidad = 1 + i % 5;
                Callable<Integer> tarea = () -> {
                    entregar(cliente, esPar(cantidad) ? televisor : celular, cantidad).andExpect(status().isCreated());
                    return cantidad;
                };
                resultados.add(hilos.submit(tarea));
            }
            int esperado = 0;
            for (Future<Integer> r : resultados) {
                esperado += r.get();
            }
            List<Long> numeros = comoDueno().sql("SELECT numero FROM boletas WHERE rifa_id = ? ORDER BY numero")
                .param(rifa).query(Long.class).list();
            assertThat(numeros).hasSize(esperado);
            for (int i = 0; i < numeros.size(); i++) {
                assertThat(numeros.get(i)).isEqualTo(i + 1L);
            }
            assertThat(comoDueno().sql("SELECT ultimo_numero FROM rifas WHERE id = ?").param(rifa)
                .query(Long.class).single()).isEqualTo(esperado);
        } finally {
            hilos.shutdownNow();
        }
    }

    private static boolean esPar(int cantidad) {
        return cantidad % 2 == 0;
    }

    @Test
    void elQrFirmadoDetectaCualquierAlteracion() throws Exception {
        long juan = cliente("1098765432", true);
        String qr = JsonPath.read(entregar(juan, televisor, 1).andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString(), "$.boletas[0].qr");

        assertThat(firma.verificar(qr).resultado()).isEqualTo(Resultado.VALIDA);
        assertThat(firma.verificar(qr.replace("|n=1|", "|n=7|")).resultado()).isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(firma.verificar(qr.replace("|c=1098765432|", "|c=1098765433|")).resultado())
            .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(firma.verificar(qr.replace("|cp=1|", "|cp=2|")).resultado()).isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(firma.verificar("cualquier texto").resultado()).isEqualTo(Resultado.FORMATO_INVALIDO);
        // La clave vive en la base de datos (D-13): entra en el respaldo.
        assertThat(comoDueno().sql("SELECT count(*) FROM claves_firma WHERE activa").query(Long.class).single())
            .isEqualTo(1);
    }

    @Test
    void sinRifaActivaNoSeAsignaNingunNumero() throws Exception {
        long juan = cliente("1098765432", true);
        cambiarEstado(rifa, "CERRADA").andExpect(status().isOk());
        entregar(juan, televisor, 3).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("RIFA_NO_ACTIVA"));
        assertThat(comoDueno().sql("SELECT ultimo_numero FROM rifas WHERE id = ?").param(rifa)
            .query(Long.class).single()).isZero();
        assertThat(comoDueno().sql("SELECT count(*) FROM entregas").query(Long.class).single()).isZero();
    }

    @Test
    void rechazaClienteInactivoSinAutorizacionPremioAjenoOCantidadInvalida() throws Exception {
        long sinAutorizacion = cliente("1098765432", false);
        entregar(sinAutorizacion, televisor, 1).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CLIENTE_SIN_AUTORIZACION"));

        long inactivo = cliente("52123456", true);
        enviar(post("/api/clientes/" + inactivo + "/desactivar"), "{}").andExpect(status().isOk());
        entregar(inactivo, televisor, 1).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CLIENTE_INACTIVO"));

        long valido = cliente("1000000001", true);
        long otraRifa = id(post("/api/rifas"), """
            {"nombre":"Otra rifa","fechaSorteo":"2027-03-01"}""");
        long premioAjeno = JsonPath.<Number>read(enviar(post("/api/rifas/" + otraRifa + "/premios"), """
            {"nombre":"Nevera"}""").andReturn().getResponse().getContentAsString(), "$.premios[0].id").longValue();
        entregar(valido, premioAjeno, 1).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.codigo").value("PREMIO_NO_ENCONTRADO"));
        entregar(valido, televisor, 0).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[0].campo").value("cantidad"));

        assertThat(comoDueno().sql("SELECT ultimo_numero FROM rifas WHERE id = ?").param(rifa)
            .query(Long.class).single()).isZero();
    }

    @Test
    void unPremioConBoletasNoSePuedeRetirar() throws Exception {
        long juan = cliente("1098765432", true);
        entregar(juan, televisor, 1).andExpect(status().isCreated());
        enviar(post("/api/rifas/" + rifa + "/premios/" + televisor + "/retirar"), "{\"version\":0}")
            .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PREMIO_CON_BOLETAS"));
    }

    @Test
    void elOperadorEntregaPeroSoloVeSusPropiasEntregas() throws Exception {
        long juan = cliente("1098765432", true);
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        String respuesta = entregarComo(admin, juan, televisor, 1).andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        long deAdmin = JsonPath.<Number>read(respuesta, "$.id").longValue();

        entregarComo(operador, juan, celular, 2).andExpect(status().isCreated());
        mvc.perform(get("/api/entregas/" + deAdmin).session(operador)).andExpect(status().isNotFound());
        mvc.perform(get("/api/entregas").param("rifa", "" + rifa).session(operador))
            .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].cantidad").value(2));
        mvc.perform(get("/api/entregas").param("rifa", "" + rifa).session(admin)).andExpect(jsonPath("$", hasSize(2)));
    }

    // ───────────── apoyo ─────────────

    private ResultActions cambiarEstado(long id, String estado) throws Exception {
        int version = comoDueno().sql("SELECT version FROM rifas WHERE id = ?").param(id).query(Integer.class).single();
        return enviar(post("/api/rifas/" + id + "/estado"), """
            {"estado":"%s","version":%d}""".formatted(estado, version));
    }

    private ResultActions entregar(long cliente, long premio, int cantidad) throws Exception {
        return entregarComo(admin, cliente, premio, cantidad);
    }

    private ResultActions entregarComo(MockHttpSession sesion, long cliente, long premio, int cantidad)
        throws Exception {
        return mvc.perform(post("/api/entregas").session(sesion).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"rifaId":%d,"premioId":%d,"clienteId":%d,"cantidad":%d}""".formatted(rifa, premio, cliente, cantidad)));
    }

    private long cliente(String cedula, boolean autoriza) throws Exception {
        return id(post("/api/clientes"), """
            {"cedula":"%s","nombres":"Participante","apellidos":"De Prueba","telefono":"3001234567","autorizaDatos":%s}"""
            .formatted(cedula, autoriza));
    }

    private long premioNuevo(String nombre) throws Exception {
        String json = enviar(post("/api/rifas/" + rifa + "/premios"), """
            {"nombre":"%s"}""".formatted(nombre)).andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(json, "$.premios[?(@.nombre == '" + nombre + "')].id");
        return ids.getFirst().longValue();
    }

    private long id(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder peticion,
                    String cuerpo) throws Exception {
        return JsonPath.<Number>read(enviar(peticion, cuerpo).andReturn().getResponse().getContentAsString(), "$.id")
            .longValue();
    }

    private ResultActions enviar(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder peticion,
                                 String cuerpo) throws Exception {
        return mvc.perform(peticion.session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }
}
