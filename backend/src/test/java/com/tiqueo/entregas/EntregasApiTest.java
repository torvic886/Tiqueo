package com.tiqueo.entregas;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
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

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.dao.DataIntegrityViolationException;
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
            .andExpect(jsonPath("$.boletas[0].qr", matchesPattern("[A-Z ]+ CC 1098765432 TQ2\\." + rifa + "\\.1\\.1\\.\\d+\\.[0-9A-V]{26}")));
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
        assertThat(firma.verificar(qr.replace("TQ2." + rifa + ".1.1.", "TQ2." + rifa + ".7.1.")).resultado()).isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(firma.verificar(qr.replace("CC 1098765432", "CC 1098765433")).resultado())
            .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(firma.verificar(qr.replace("TQ2." + rifa + ".1.1.", "TQ2." + rifa + ".1.2.")).resultado())
            .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(firma.verificar("X" + qr).resultado()).isEqualTo(Resultado.FIRMA_INVALIDA);
        // Un lector USB con Bloq Mayús escribe en minúsculas.
        assertThat(firma.verificar(qr.toLowerCase(java.util.Locale.ROOT)).resultado()).isEqualTo(Resultado.VALIDA);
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

    /** C-02: la base falla cuando el bloque ya está reservado y parte de las boletas ya se insertó. */
    @Test
    void siFallaAMitadDeLaEntregaNoSePierdeNiSeSaltaNingunNumero() throws Exception {
        long juan = cliente("1098765432", true);
        entregar(juan, televisor, 2).andExpect(status().isCreated());
        JdbcClient dueno = comoDueno();
        dueno.sql("""
            CREATE FUNCTION falla_de_prueba() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN
                IF NEW.numero = 5 THEN RAISE EXCEPTION 'falla de prueba'; END IF;
                RETURN NEW;
            END $$""").update();
        dueno.sql("CREATE TRIGGER falla_de_prueba BEFORE INSERT ON boletas FOR EACH ROW "
            + "EXECUTE FUNCTION falla_de_prueba()").update();
        try {
            entregar(juan, celular, 4).andExpect(status().isInternalServerError());
        } finally {
            dueno.sql("DROP TRIGGER falla_de_prueba ON boletas").update();
            dueno.sql("DROP FUNCTION falla_de_prueba()").update();
        }
        assertThat(dueno.sql("SELECT ultimo_numero FROM rifas WHERE id = ?").param(rifa).query(Long.class).single())
            .isEqualTo(2);
        for (String tabla : List.of("boletas", "trabajos_impresion")) {
            assertThat(dueno.sql("SELECT count(*) FROM " + tabla).query(Long.class).single()).as(tabla).isEqualTo(2);
        }
        assertThat(dueno.sql("SELECT count(*) FROM entregas").query(Long.class).single()).isEqualTo(1);
        // La siguiente entrega sigue justo después de la última que sí quedó.
        entregar(juan, celular, 4).andExpect(status().isCreated())
            .andExpect(jsonPath("$.numeroDesde").value(3)).andExpect(jsonPath("$.numeroHasta").value(6));
    }

    /** C-04: aunque el código fallara, la base no acepta un premio de otra rifa. */
    @Test
    void laBaseRechazaUnaEntregaConUnPremioDeOtraRifa() throws Exception {
        long juan = cliente("1098765432", true);
        long otra = id(post("/api/rifas"), """
            {"nombre":"Otra rifa","fechaSorteo":"2027-03-01"}""");
        long usuario = comoDueno().sql("SELECT id FROM usuarios").query(Long.class).single();
        assertThatThrownBy(() -> comoDueno().sql("""
                INSERT INTO entregas (rifa_id, premio_id, cliente_id, usuario_id, cantidad, numero_desde, numero_hasta)
                VALUES (?, ?, ?, ?, 1, 1, 1)""").param(otra).param(televisor).param(juan).param(usuario).update())
            .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("fk_entregas_premio");
    }

    /** C-05: al cambiar la clave, las boletas ya impresas siguen siendo auténticas. */
    @Test
    void conUnaClaveNuevaLasBoletasAnterioresSiguenSiendoValidas() throws Exception {
        long juan = cliente("1098765432", true);
        String anterior = qrDe(entregar(juan, televisor, 1));
        comoDueno().sql("UPDATE claves_firma SET activa = false").update();
        comoDueno().sql("INSERT INTO claves_firma (clave) VALUES (decode(repeat('ab', 32), 'hex'))").update();
        String nueva = qrDe(entregar(juan, televisor, 1));

        assertThat(anterior.split("\\.")[4]).isNotEqualTo(nueva.split("\\.")[4]);
        assertThat(firma.verificar(anterior).resultado()).isEqualTo(Resultado.VALIDA);
        assertThat(firma.verificar(nueva).resultado()).isEqualTo(Resultado.VALIDA);
    }

    private static String qrDe(ResultActions entrega) throws Exception {
        return JsonPath.read(entrega.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),
            "$.boletas[0].qr");
    }

    /** RF-RIF-06 y RF-CLI-05: el resumen de la rifa y las boletas del cliente en cada rifa. */
    @Test
    void resumeLaRifaYLasBoletasDelClientePorRifa() throws Exception {
        long juan = cliente("1098765432", true);
        long maria = cliente("52123456", true);
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        entregar(juan, televisor, 3).andExpect(status().isCreated());
        entregarComo(operador, juan, celular, 2).andExpect(status().isCreated());
        long anulada = JsonPath.<Number>read(entregar(maria, televisor, 1).andReturn().getResponse()
            .getContentAsString(), "$.boletas[0].id").longValue();
        enviar(post("/api/boletas/" + anulada + "/anular"), "{\"motivo\":\"Prueba\"}").andExpect(status().isOk());

        // María solo tenía la boleta anulada: ya no participa.
        for (MockHttpSession sesion : List.of(admin, operador)) {
            mvc.perform(get("/api/rifas/" + rifa + "/resumen").session(sesion)).andExpect(status().isOk())
                .andExpect(jsonPath("$.entregadas").value(6)).andExpect(jsonPath("$.anuladas").value(1))
                .andExpect(jsonPath("$.participantes").value(1))
                .andExpect(jsonPath("$.premios[*].premioId", contains((int) televisor, (int) celular)))
                .andExpect(jsonPath("$.premios[*].entregadas", contains(4, 2)))
                .andExpect(jsonPath("$.premios[*].anuladas", contains(1, 0)));
        }
        mvc.perform(get("/api/rifas/999999/resumen").session(admin)).andExpect(status().isNotFound());

        mvc.perform(get("/api/boletas/por-rifa").param("cliente", "" + juan).session(admin))
            .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].rifa").value("Rifa de prueba"))
            .andExpect(jsonPath("$[0].emitidas").value(5)).andExpect(jsonPath("$[0].anuladas").value(0));
        // El operador solo cuenta lo que él entregó.
        mvc.perform(get("/api/boletas/por-rifa").param("cliente", "" + juan).session(operador))
            .andExpect(jsonPath("$[0].emitidas").value(2));
        mvc.perform(get("/api/boletas/por-rifa").param("cliente", "" + maria).session(operador))
            .andExpect(jsonPath("$", hasSize(0)));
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
