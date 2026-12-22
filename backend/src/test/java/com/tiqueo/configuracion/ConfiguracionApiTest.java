package com.tiqueo.configuracion;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import com.tiqueo.soporte.PruebaIntegracion;

/** F11 · Ajustes y logo de la boleta (RF-CFG-01, RF-BOL-04). */
class ConfiguracionApiTest extends PruebaIntegracion {

    private MockHttpSession admin;

    @BeforeEach
    void entrar() throws Exception {
        admin = crearAdmin();
    }

    @Test
    void guardaLosAjustesYAuditaSoloLoQueCambio() throws Exception {
        mvc.perform(get("/api/configuracion").session(admin)).andExpect(jsonPath("$.nombreVisible").value("Tiqueo"))
            .andExpect(jsonPath("$.confirmarCantidadMayorA").value(20))
            .andExpect(jsonPath("$.logoActualizadoEn").isEmpty());
        guardar("{\"nombreVisible\":\"  Tienda   La Ñapa \",\"mensajeAgradecimiento\":\"¡Gracias por participar!\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.nombreVisible").value("Tienda La Ñapa"))
            .andExpect(jsonPath("$.confirmarCantidadMayorA").value(20));
        assertThat(comoDueno().sql("SELECT detalle::text FROM auditoria WHERE accion = 'CONFIGURACION_EDITADA'")
            .query(String.class).single()).contains("Tienda La Ñapa").doesNotContain("mensajeAgradecimiento");
        guardar("{\"nombreVisible\":\"Tienda La Ñapa\"}").andExpect(status().isOk());
        assertThat(acciones()).containsOnlyOnce("CONFIGURACION_EDITADA");

        guardar("{\"nombreVisible\":\" \",\"confirmarCantidadMayorA\":0}").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[?(@.campo == 'nombreVisible')]").exists())
            .andExpect(jsonPath("$.errores[?(@.campo == 'confirmarCantidadMayorA')]").exists());
    }

    @Test
    void elLogoSeGuardaEnBlancoYNegroYSePuedeQuitar() throws Exception {
        mvc.perform(get("/api/configuracion/logo").session(admin)).andExpect(status().isNotFound());
        BufferedImage imagen = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 100; x++) {
            for (int y = 0; y < 100; y++) {
                imagen.setRGB(x, y, 0xFFFFFF);
            }
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(imagen, "png", png);
        subir(png.toByteArray()).andExpect(status().isOk()).andExpect(jsonPath("$.logoActualizadoEn").isNotEmpty());
        mvc.perform(get("/api/configuracion/logo").session(admin)).andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.IMAGE_PNG));
        subir("texto".getBytes()).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[0].campo").value("logo"));
        mvc.perform(delete("/api/configuracion/logo").session(admin).with(csrf())).andExpect(status().isOk())
            .andExpect(jsonPath("$.logoActualizadoEn").isEmpty());
        assertThat(acciones()).containsSubsequence("LOGO_CAMBIADO", "LOGO_RETIRADO");
    }

    @Test
    void elOperadorSoloConoceLoQueUsaGenerar() throws Exception {
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        guardar("{\"confirmarCantidadMayorA\":50}").andExpect(status().isOk());
        mvc.perform(get("/api/configuracion/operacion").session(operador)).andExpect(status().isOk())
            .andExpect(jsonPath("$.confirmarCantidadMayorA").value(50));
        mvc.perform(get("/api/configuracion").session(operador)).andExpect(status().isForbidden());
        mvc.perform(get("/api/configuracion/logo").session(operador)).andExpect(status().isForbidden());
        mvc.perform(put("/api/configuracion").session(operador).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"nombreVisible\":\"Otro\"}")).andExpect(status().isForbidden());
    }

    private ResultActions guardar(String cuerpo) throws Exception {
        return mvc.perform(put("/api/configuracion").session(admin).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private ResultActions subir(byte[] archivo) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, "/api/configuracion/logo")
            .file(new MockMultipartFile("logo", "logo.png", "image/png", archivo)).session(admin).with(csrf()));
    }
}
