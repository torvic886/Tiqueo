package com.tiqueo.rifas;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.mock.web.MockMultipartFile;
import org.springframework.http.HttpMethod;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tiqueo.soporte.PruebaIntegracion;

/** F4 · Rifas y premios (RF-RIF, RN-RIF). Datos sintéticos. */
class RifasApiTest extends PruebaIntegracion {

    private MockHttpSession admin;

    @BeforeEach
    void administrador() throws Exception {
        admin = crearAdmin();
    }

    @Test
    void creaUnaRifaConTresPremiosLaActivaCierraYReabre() throws Exception {
        long id = crearRifa("Rifa Navideña 2026");
        agregarPremio(id, "Televisor 55\"").andExpect(status().isCreated());
        agregarPremio(id, "Celular gama alta").andExpect(status().isCreated());
        agregarPremio(id, "Bono $500.000").andExpect(status().isCreated())
            .andExpect(jsonPath("$.premios[*].orden", contains(1, 2, 3)))
            .andExpect(jsonPath("$.transiciones", containsInAnyOrder("ACTIVA", "CANCELADA")));

        estado(id, "ACTIVA", null).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACTIVA"));
        estado(id, "CERRADA", null).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CERRADA"));
        estado(id, "ACTIVA", null).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACTIVA"));

        assertThat(acciones()).containsSubsequence("RIFA_CREADA", "PREMIO_CREADO", "RIFA_ACTIVADA", "RIFA_CERRADA",
            "RIFA_REABIERTA");
    }

    @Test
    void noSeActivaSinPremiosYRechazaTransicionesInvalidas() throws Exception {
        long id = crearRifa("Día de la Madre");
        estado(id, "ACTIVA", null).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("RIFA_SIN_PREMIOS"));
        estado(id, "CERRADA", null).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));

        agregarPremio(id, "Licuadora").andExpect(status().isCreated());
        estado(id, "ACTIVA", null).andExpect(status().isOk());
        estado(id, "SORTEADA", null).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));

        estado(id, "CANCELADA", null).andExpect(status().isOk());
        estado(id, "ACTIVA", null).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));
        editar(id, "Otro nombre", "2027-05-09", null).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("RIFA_NO_EDITABLE"));
    }

    @Test
    void validaLosDatosDeLaRifaYDelPremio() throws Exception {
        mvc.perform(post("/api/rifas").session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"   \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[*].campo", containsInAnyOrder("nombre", "fechaSorteo")));

        long id = crearRifa("Aniversario");
        agregarPremio(id, " ").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[0].campo").value("nombre"));
    }

    @Test
    void elAdministradorCambiaElOrdenDeLosPremios() throws Exception {
        long id = crearRifa("Rifa de prueba");
        for (String nombre : List.of("Uno", "Dos", "Tres", "Cuatro")) {
            agregarPremio(id, nombre).andExpect(status().isCreated());
        }
        List<Long> p = comoDueno().sql("SELECT id FROM premios ORDER BY orden").query(Long.class).list();
        mvc.perform(post("/api/rifas/" + id + "/premios/" + p.get(1) + "/retirar").session(admin).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());

        ordenar(admin, id, List.of(p.get(3), p.get(0), p.get(2))).andExpect(status().isOk())
            .andExpect(jsonPath("$.premios[*].nombre", contains("Cuatro", "Uno", "Tres", "Dos")))
            .andExpect(jsonPath("$.premios[*].orden", contains(1, 2, 3, 4)));
        // Una lista incompleta, repetida o con un premio retirado significa que la pantalla quedó desactualizada.
        for (List<Long> mala : List.of(List.of(p.get(0)), List.of(p.get(0), p.get(0), p.get(2)),
                List.of(p.get(0), p.get(1), p.get(2)))) {
            ordenar(admin, id, mala).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CONFLICTO_EDICION"));
        }
        ordenar(crearUsuario(admin, "operador1", "OPE"), id, List.of(p.get(0), p.get(2), p.get(3)))
            .andExpect(status().isForbidden());
        agregarPremio(id, "Cinco").andExpect(jsonPath("$.premios[4].orden").value(5));
        assertThat(acciones()).contains("PREMIOS_ORDENADOS");
    }

    @Test
    void laImagenDelPremioSeReduceYSoloLaCambiaElAdministrador() throws Exception {
        long id = crearRifa("Rifa de prueba");
        long premio = JsonPath.<Number>read(agregarPremio(id, "Televisor").andExpect(jsonPath("$.premios[0].conImagen")
            .value(false)).andReturn().getResponse().getContentAsString(), "$.premios[0].id").longValue();
        String ruta = "/api/rifas/" + id + "/premios/" + premio + "/imagen";
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        mvc.perform(get(ruta).session(admin)).andExpect(status().isNotFound());

        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1600, 1000, BufferedImage.TYPE_INT_ARGB), "png", png);
        subir(operador, ruta, png.toByteArray(), 0).andExpect(status().isForbidden());
        subir(admin, ruta, png.toByteArray(), 0).andExpect(status().isOk())
            .andExpect(jsonPath("$.premios[0].conImagen").value(true))
            .andExpect(jsonPath("$.premios[0].version").value(1));
        byte[] guardada = mvc.perform(get(ruta).session(operador)).andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.IMAGE_JPEG)).andReturn().getResponse().getContentAsByteArray();
        BufferedImage leida = ImageIO.read(new ByteArrayInputStream(guardada));
        assertThat(leida.getWidth()).isEqualTo(800);
        assertThat(leida.getHeight()).isEqualTo(500);
        // Sin sesión no se ve.
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());

        subir(admin, ruta, png.toByteArray(), 0).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CONFLICTO_EDICION"));
        subir(admin, ruta, "<svg onload='x'/>".getBytes(), 1).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[0].campo").value("imagen"));
        subir(admin, ruta, new byte[1024 * 1024 + 1], 1).andExpect(status().isBadRequest());

        mvc.perform(delete(ruta).param("version", "1").session(admin).with(csrf())).andExpect(status().isOk())
            .andExpect(jsonPath("$.premios[0].conImagen").value(false));
        assertThat(acciones()).containsSubsequence("PREMIO_IMAGEN_CAMBIADA", "PREMIO_IMAGEN_RETIRADA");
    }

    private ResultActions ordenar(MockHttpSession sesion, long rifa, List<Long> premios) throws Exception {
        return mvc.perform(put("/api/rifas/" + rifa + "/premios/orden").session(sesion).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"premios\":" + premios + "}"));
    }

    private ResultActions subir(MockHttpSession sesion, String ruta, byte[] archivo, int version) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, ruta).file(new MockMultipartFile("imagen", "foto.png", "image/png",
            archivo)).param("version", "" + version).session(sesion).with(csrf()));
    }

    @Test
    void elOperadorConsultaPeroNoModifica() throws Exception {
        long id = crearRifa("Rifa de prueba");
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");

        mvc.perform(get("/api/rifas").session(operador)).andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/rifas/" + id).session(operador)).andExpect(status().isOk());
        mvc.perform(post("/api/rifas").session(operador).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Intrusa\",\"fechaSorteo\":\"2027-01-30\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/rifas/" + id + "/premios").session(operador).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Premio\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/rifas/" + id + "/estado").session(operador).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"ACTIVA\",\"version\":0}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void laEdicionQuedaAuditadaConElValorAnteriorYElNuevo() throws Exception {
        long id = crearRifa("Rifa Navideña");
        editar(id, "Rifa Navideña 2026", "2027-02-15", "Aut. 2026-0451").andExpect(status().isOk())
            .andExpect(jsonPath("$.nombre").value("Rifa Navideña 2026"))
            .andExpect(jsonPath("$.autorizacion").value("Aut. 2026-0451"));

        String detalle = comoDueno().sql("SELECT detalle::text FROM auditoria WHERE accion = 'RIFA_EDITADA'")
            .query(String.class).single();
        assertThat(JsonPath.<String>read(detalle, "$.antes.nombre")).isEqualTo("Rifa Navideña");
        assertThat(JsonPath.<String>read(detalle, "$.despues.nombre")).isEqualTo("Rifa Navideña 2026");
        assertThat(JsonPath.<String>read(detalle, "$.despues.fechaSorteo")).isEqualTo("2027-02-15");

        // Con la versión anterior, otro administrador recibe un conflicto.
        mvc.perform(put("/api/rifas/" + id).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Otra\",\"fechaSorteo\":\"2027-02-15\",\"version\":0}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CONFLICTO_EDICION"));
    }

    @Test
    void conBoletasEntregadasLaAutorizacionNoCambiaYCancelarPideMotivo() throws Exception {
        long id = crearRifa("Rifa con boletas");
        editar(id, "Rifa con boletas", "2027-01-30", "Aut. 1").andExpect(status().isOk());
        agregarPremio(id, "Nevera").andExpect(status().isCreated());
        estado(id, "ACTIVA", null).andExpect(status().isOk());
        // Simula boletas entregadas (la entrega real llega en F5).
        comoDueno().sql("UPDATE rifas SET ultimo_numero = 25 WHERE id = ?").param(id).update();

        editar(id, "Rifa con boletas", "2027-01-30", "Aut. 2").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[0].campo").value("autorizacion"));
        editar(id, "Rifa renombrada", "2027-02-15", "Aut. 1").andExpect(status().isOk())
            .andExpect(jsonPath("$.tieneBoletas").value(true))
            .andExpect(jsonPath("$.ultimoNumero").value(25));

        estado(id, "CANCELADA", null).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[0].campo").value("motivo"));
        estado(id, "CANCELADA", "El proveedor no entregó los premios").andExpect(status().isOk());
        String motivo = comoDueno().sql("SELECT detalle->>'motivo' FROM auditoria WHERE accion = 'RIFA_CANCELADA'")
            .query(String.class).single();
        assertThat(motivo).isEqualTo("El proveedor no entregó los premios");
    }

    @Test
    void unaRifaActivaNoSeQuedaSinPremios() throws Exception {
        long id = crearRifa("Rifa de un premio");
        agregarPremio(id, "Bicicleta").andExpect(status().isCreated());
        agregarPremio(id, "Patineta").andExpect(status().isCreated());
        long patineta = premioId(id, 1);
        retirar(id, patineta, 0).andExpect(status().isOk())
            .andExpect(jsonPath("$.premios[1].retirado").value(true));

        estado(id, "ACTIVA", null).andExpect(status().isOk());
        retirar(id, premioId(id, 0), 0).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("ULTIMO_PREMIO"));
    }

    @Test
    void elSelectorSoloOfreceRifasActivas() throws Exception {
        long activa = crearRifa("Activa");
        agregarPremio(activa, "Premio").andExpect(status().isCreated());
        estado(activa, "ACTIVA", null).andExpect(status().isOk());
        crearRifa("Borrador");

        mvc.perform(get("/api/rifas?activas=true").session(admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].nombre").value("Activa"))
            .andExpect(jsonPath("$[0].premios").value(1));
    }

    @Test
    void renombrarUnPremioQuedaAuditado() throws Exception {
        long id = crearRifa("Rifa");
        agregarPremio(id, "Televisor").andExpect(status().isCreated());
        mvc.perform(put("/api/rifas/" + id + "/premios/" + premioId(id, 0)).session(admin).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Televisor 55 pulgadas\",\"descripcion\":\"Smart TV 4K\",\"version\":0}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.premios[0].nombre").value("Televisor 55 pulgadas"));
        assertThat(acciones()).contains("PREMIO_EDITADO");
    }

    // ───────────── apoyo ─────────────

    private long crearRifa(String nombre) throws Exception {
        String cuerpo = mvc.perform(post("/api/rifas").session(admin).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"nombre":"%s","descripcion":"Rifa sintética","fechaSorteo":"2027-01-30"}""".formatted(nombre)))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.estado").value("BORRADOR"))
            .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(cuerpo, "$.id")).longValue();
    }

    private ResultActions agregarPremio(long rifa, String nombre) throws Exception {
        return mvc.perform(post("/api/rifas/" + rifa + "/premios").session(admin).with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"nombre\":" + comillas(nombre) + "}"));
    }

    private ResultActions estado(long rifa, String estado, String motivo) throws Exception {
        return mvc.perform(post("/api/rifas/" + rifa + "/estado").session(admin).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"%s\",\"motivo\":%s,\"version\":%d}"
                .formatted(estado, motivo == null ? "null" : comillas(motivo), version(rifa))));
    }

    private ResultActions editar(long rifa, String nombre, String fecha, String autorizacion) throws Exception {
        return mvc.perform(put("/api/rifas/" + rifa).session(admin).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content(
                "{\"nombre\":%s,\"fechaSorteo\":\"%s\",\"autorizacion\":%s,\"version\":%d}".formatted(comillas(nombre),
                    fecha, autorizacion == null ? "null" : comillas(autorizacion), version(rifa))));
    }

    private ResultActions retirar(long rifa, long premio, int version) throws Exception {
        return mvc.perform(post("/api/rifas/" + rifa + "/premios/" + premio + "/retirar").session(admin).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"));
    }

    private static int version(long rifa) {
        return comoDueno().sql("SELECT version FROM rifas WHERE id = ?").param(rifa).query(Integer.class).single();
    }

    private static long premioId(long rifa, int posicion) {
        return comoDueno().sql("SELECT id FROM premios WHERE rifa_id = ? ORDER BY orden").param(rifa)
            .query(Long.class).list().get(posicion);
    }

    private static String comillas(String texto) {
        return "\"" + texto.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
