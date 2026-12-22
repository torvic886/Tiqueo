package com.tiqueo.reportes;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tiqueo.soporte.PruebaIntegracion;

/** F10 · Cada reporte cuadra con datos sintéticos conocidos (RF-REP-01 a 09). */
class ReportesApiTest extends PruebaIntegracion {

    private static final List<String> TODOS = List.of("boletas", "clientes", "cantidades", "participantes", "anuladas",
        "impresion", "ganadores", "importaciones");

    private MockHttpSession admin;
    private MockHttpSession operador;
    private long rifa;
    private long televisor;
    private long celular;

    /**
     * 1 a 5: Juan, televisor, ADM, 10/12 (la 5 anulada el 12/12). 6 y 7: María, celular, OPE, 12/12 a las 23:30
     * de Colombia (13/12 en UTC). 8: Juan, celular, OPE, 12/12, con una reimpresión fallida. La 6 ganó el celular.
     */
    @BeforeEach
    void datosConocidos() throws Exception {
        admin = crearAdmin();
        operador = crearUsuario(admin, "operador1", "OPE");
        rifa = id(enviar(admin, "/api/rifas", "{\"nombre\":\"Rifa de prueba\",\"fechaSorteo\":\"2027-01-30\"}"));
        televisor = premio("Televisor");
        celular = premio("Celular");
        int version = comoDueno().sql("SELECT version FROM rifas WHERE id = ?").param(rifa).query(Integer.class).single();
        enviar(admin, "/api/rifas/" + rifa + "/estado", "{\"estado\":\"ACTIVA\",\"version\":" + version + "}");
        long juan = cliente("1098765432", "Juan");
        long maria = cliente("52123456", "María");
        entregar(admin, juan, televisor, 5, "2026-12-10T15:00:00Z");
        entregar(operador, maria, celular, 2, "2026-12-13T04:30:00Z");
        entregar(operador, juan, celular, 1, "2026-12-12T15:00:00Z");
        enviar(admin, "/api/boletas/" + boleta(5) + "/anular", "{\"motivo\":\"=1+1\"}").andExpect(status().isOk());
        ejecutar("UPDATE anulaciones SET creado_en = '2026-12-12T16:00:00Z'");
        ejecutar("UPDATE boletas SET copia_actual = 2 WHERE numero = 8");
        ejecutar("INSERT INTO trabajos_impresion (boleta_id, tipo, numero_copia, motivo, estado, error_detalle, "
            + "solicitado_por) SELECT b.id, 'REIMPRESION', 2, 'Papel atascado', 'FALLIDO', 'Sin papel', e.usuario_id "
            + "FROM boletas b JOIN entregas e ON e.id = b.entrega_id WHERE b.numero = 8");
        ejecutar("INSERT INTO ganadores (rifa_id, premio_id, boleta_id, cliente_id, numero_copia, verificado_qr, "
            + "usuario_id) SELECT rifa_id, premio_id, id, cliente_id, 1, true, (SELECT id FROM usuarios WHERE usuario "
            + "= 'admin') FROM boletas WHERE numero = 6");
        ejecutar("INSERT INTO importaciones (archivo_nombre, hoja, mapeo_columnas, total_filas, creados, actualizados, "
            + "omitidos, con_error, usuario_id) SELECT 'clientes.xlsx', 'Hoja1', '{}', 10, 5, 2, 2, 1, id FROM usuarios "
            + "WHERE usuario = 'admin'");
    }

    @Test
    void losIndicadoresCuadranYElGraficoMuestraLosDiasSinEntregas() throws Exception {
        resumen(admin, "").andExpect(jsonPath("$.indicadores.entregadas").value(8))
            .andExpect(jsonPath("$.indicadores.participantes").value(2))
            .andExpect(jsonPath("$.indicadores.maximo").value(5))
            .andExpect(jsonPath("$.indicadores.anuladas").value(1))
            .andExpect(jsonPath("$.indicadores.reimpresas").value(1))
            .andExpect(jsonPath("$.indicadores.entregadasHoy").value(0))
            .andExpect(jsonPath("$.agrupacion").value("DIA"))
            .andExpect(jsonPath("$.serie", hasSize(3)))
            .andExpect(jsonPath("$.serie[0].boletas").value(5))
            .andExpect(jsonPath("$.serie[1].boletas").value(0))
            // Las 23:30 del 12 en Colombia cuentan el 12, aunque en UTC ya sea 13.
            .andExpect(jsonPath("$.serie[2].fecha").value("2026-12-12"))
            .andExpect(jsonPath("$.serie[2].boletas").value(3));
        resumen(admin, "desde=2026-12-12&hasta=2026-12-12").andExpect(jsonPath("$.indicadores.entregadas").value(3));
        resumen(admin, "premio=" + televisor).andExpect(jsonPath("$.indicadores.entregadas").value(5));
        resumen(admin, "cedula=1.098.765.432").andExpect(jsonPath("$.indicadores.entregadas").value(6));
        resumen(admin, "rifa=999999").andExpect(jsonPath("$.serie", hasSize(0)))
            .andExpect(jsonPath("$.indicadores.entregadas").value(0));
    }

    @Test
    void conMasDeDosMesesElGraficoAgrupaPorMes() throws Exception {
        ejecutar("UPDATE entregas SET creado_en = '2026-09-20T15:00:00Z' WHERE numero_desde = 1");
        resumen(admin, "").andExpect(jsonPath("$.agrupacion").value("MES")).andExpect(jsonPath("$.serie", hasSize(4)))
            .andExpect(jsonPath("$.serie[0].fecha").value("2026-09-01"))
            .andExpect(jsonPath("$.serie[0].boletas").value(5))
            .andExpect(jsonPath("$.serie[3].boletas").value(3));
    }

    @Test
    void lasBoletasSalenConSuNumeroYSuEstado() throws Exception {
        List<List<String>> filas = excel(admin, "boletas", "rifa=" + rifa);
        assertThat(filas).hasSize(8);
        assertThat(filas.getFirst()).containsExactly("Rifa de prueba", "Televisor", "000001", "1098765432",
            "Juan De Prueba", "10/12/2026 10:00", "Administradora de Prueba", "Vigente");
        assertThat(filas.get(4)).contains("000005", "Anulada");
        assertThat(excel(admin, "boletas", "premio=" + celular)).extracting(f -> f.get(2))
            .containsExactly("000006", "000007", "000008");
        assertThat(excel(admin, "clientes", "cedula=52123456")).extracting(f -> f.get(4))
            .containsExactly("000006", "000007");
    }

    @Test
    void lasCantidadesYElRankingCuadran() throws Exception {
        assertThat(excel(admin, "cantidades", "")).containsExactly(
            List.of("12/12/2026", "Rifa de prueba", "Celular", "Usuario operador1", "2", "3", "0", "3"),
            List.of("10/12/2026", "Rifa de prueba", "Televisor", "Administradora de Prueba", "1", "5", "1", "4"));
        assertThat(excel(admin, "participantes", "")).containsExactly(
            List.of("1", "1098765432", "Juan De Prueba", "2", "5", "1"),
            List.of("2", "52123456", "María De Prueba", "1", "2", "0"));
    }

    @Test
    void anuladasImpresionGanadoresEImportacionesCuadran() throws Exception {
        // El motivo "=1+1" queda como texto: el Excel no trae fórmulas.
        assertThat(excel(admin, "anuladas", "desde=2026-12-12&hasta=2026-12-12")).containsExactly(
            List.of("Rifa de prueba", "Televisor", "000005", "1098765432", "Juan De Prueba", "12/12/2026 11:00",
                "Administradora de Prueba", "=1+1"));
        List<List<String>> trabajos = excel(admin, "impresion", "");
        assertThat(trabajos).hasSize(9);
        assertThat(trabajos.getFirst()).contains("000008", "Reimpresión", "2", "Falló", "Papel atascado · Sin papel");
        assertThat(excel(admin, "ganadores", "")).singleElement().satisfies(
            f -> assertThat(f).contains("Celular", "000006", "María De Prueba", "Firma del QR"));
        assertThat(excel(admin, "importaciones", "rifa=" + rifa)).singleElement().satisfies(
            f -> assertThat(f).contains("clientes.xlsx", "10", "5", "2", "1"));
    }

    @Test
    void elPdfLlevaElTituloLosFiltrosYLosDatos() throws Exception {
        for (String tipo : TODOS) {
            byte[] pdf = descargar(admin, tipo, "pdf", "").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray();
            assertThat(new String(pdf, 0, 5)).as(tipo).isEqualTo("%PDF-");
        }
        byte[] pdf = descargar(admin, "boletas", "pdf", "rifa=" + rifa + "&desde=2026-12-10&hasta=2026-12-10")
            .andReturn().getResponse().getContentAsByteArray();
        try (PdfReader lector = new PdfReader(pdf)) {
            String texto = new PdfTextExtractor(lector).getTextFromPage(1);
            assertThat(texto).contains("Boletas por rifa y premio", "sorteo 30/01/2027", "10/12/2026 a 10/12/2026",
                "000001", "000005", "Página 1").doesNotContain("000006");
        }
    }

    @Test
    void elOperadorSoloVeLoQueElEntrego() throws Exception {
        long adminId = comoDueno().sql("SELECT id FROM usuarios WHERE usuario = 'admin'").query(Long.class).single();
        // Aunque pida las de otro usuario, recibe solo las suyas.
        resumen(operador, "usuario=" + adminId).andExpect(jsonPath("$.indicadores.entregadas").value(3))
            .andExpect(jsonPath("$.indicadores.anuladas").value(0));
        assertThat(excel(operador, "boletas", "usuario=" + adminId)).extracting(f -> f.get(2))
            .containsExactly("000006", "000007", "000008");
        assertThat(excel(operador, "clientes", "")).hasSize(3);
        assertThat(excel(operador, "cantidades", "")).hasSize(1);
        assertThat(excel(operador, "participantes", "")).extracting(f -> f.get(4)).containsExactly("2", "1");
        assertThat(excel(operador, "anuladas", "")).isEmpty();
        assertThat(excel(operador, "impresion", "")).hasSize(4);
        assertThat(excel(operador, "ganadores", "")).hasSize(1);
        descargar(operador, "importaciones", "xlsx", "").andExpect(status().isForbidden());
        for (String tipo : TODOS) {
            mvc.perform(get("/api/reportes/" + tipo + "?formato=xlsx")).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void avisaSiElPdfEsMuyGrandeYRechazaPeticionesMalFormadas() throws Exception {
        ejecutar("INSERT INTO importaciones (archivo_nombre, hoja, mapeo_columnas, total_filas, creados, actualizados, "
            + "omitidos, con_error, usuario_id) SELECT 'a' || n, 'h', '{}', 1, 1, 0, 0, 0, (SELECT id FROM usuarios "
            + "WHERE usuario = 'admin') FROM generate_series(1, 5000) n");
        descargar(admin, "importaciones", "pdf", "").andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("REPORTE_MUY_GRANDE"));
        ejecutar("DELETE FROM importaciones WHERE archivo_nombre = 'a1'");
        descargar(admin, "importaciones", "pdf", "").andExpect(status().isOk());
        assertThat(excel(admin, "importaciones", "")).hasSize(5000);
        descargar(admin, "otro", "pdf", "").andExpect(status().isNotFound());
        descargar(admin, "boletas", "csv", "").andExpect(status().isNotFound());
        descargar(admin, "boletas", "pdf", "desde=2026-12-31&hasta=2026-12-01").andExpect(status().isBadRequest());
        descargar(admin, "boletas", "pdf", "desde=ayer").andExpect(status().isBadRequest());
    }

    // ───────────── apoyo ─────────────

    private ResultActions resumen(MockHttpSession sesion, String filtros) throws Exception {
        return mvc.perform(get("/api/reportes/resumen?" + filtros).session(sesion)).andExpect(status().isOk());
    }

    private ResultActions descargar(MockHttpSession sesion, String tipo, String formato, String filtros) throws Exception {
        return mvc.perform(get("/api/reportes/" + tipo + "?formato=" + formato + "&" + filtros).session(sesion));
    }

    /** Filas de datos tal como se ven en Excel. */
    private List<List<String>> excel(MockHttpSession sesion, String tipo, String filtros) throws Exception {
        byte[] archivo = descargar(sesion, tipo, "xlsx", filtros).andExpect(status().isOk()).andReturn().getResponse()
            .getContentAsByteArray();
        DataFormatter formato = new DataFormatter();
        try (Workbook libro = WorkbookFactory.create(new ByteArrayInputStream(archivo))) {
            Sheet hoja = libro.getSheetAt(0);
            int columnas = hoja.getRow(3).getLastCellNum();
            List<List<String>> filas = new ArrayList<>();
            for (int i = 4; i <= hoja.getLastRowNum(); i++) {
                Row fila = hoja.getRow(i);
                List<String> valores = new ArrayList<>();
                for (int c = 0; c < columnas; c++) {
                    valores.add(formato.formatCellValue(fila.getCell(c)));
                }
                filas.add(valores);
            }
            if (filas.size() == 1 && filas.getFirst().getFirst().startsWith("No hay datos")) {
                return List.of();
            }
            return filas;
        }
    }

    private void entregar(MockHttpSession sesion, long cliente, long premio, int cantidad, String momento) throws Exception {
        long entrega = id(enviar(sesion, "/api/entregas", "{\"rifaId\":%d,\"premioId\":%d,\"clienteId\":%d,\"cantidad\":%d}"
            .formatted(rifa, premio, cliente, cantidad)));
        ejecutar("UPDATE entregas SET creado_en = '" + momento + "' WHERE id = " + entrega);
        ejecutar("UPDATE boletas SET creado_en = '" + momento + "' WHERE entrega_id = " + entrega);
    }

    private static void ejecutar(String sql) {
        comoDueno().sql(sql).update();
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
