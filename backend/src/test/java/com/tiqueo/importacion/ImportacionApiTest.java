package com.tiqueo.importacion;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.apache.poi.hssf.record.crypto.Biff8EncryptionKey;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tiqueo.soporte.PruebaIntegracion;

import tools.jackson.databind.json.JsonMapper;

/** F9 · Importación de clientes desde Excel (RF-IMP, RN-IMP, C-15 y C-16). Datos sintéticos. */
class ImportacionApiTest extends PruebaIntegracion {

    private static final Object[] TITULOS = {"Cédula", "Nombres", "Apellidos", "Celular"};
    private static final Map<String, Integer> MAPEO = Map.of("cedula", 0, "nombres", 1, "apellidos", 2, "telefono", 3);

    @Autowired
    private JsonMapper json;

    private MockHttpSession admin;

    @BeforeEach
    void iniciar() throws Exception {
        admin = crearAdmin();
    }

    @Test
    void importaUnArchivoConTodosLosCasos() throws Exception {
        long ana = cliente("1098765432", "Ana", "Gómez", "3001234567");
        long luis = cliente("52876410", "Luis", "Peña", "3109876543");
        cliente("1020304050", "Eva", "Ruiz", "3205551122");
        byte[] archivo = libro(new XSSFWorkbook(), TITULOS,
            fila("1.098.765.432", "Ana María", "Gómez", "301 222 3344"),   // 2: con cambios
            fila(52876410, "Luis", "Peña Díaz", 3109876543L),              // 3: con cambios (números)
            fila("1020304050", "Eva", "Ruiz", "320-555-1122"),             // 4: igual
            fila(79555444, "  Óscar   Iván ", "Niño", 6012345),            // 5: nueva
            fila("79555444", "Repetido", "Niño", "3000000000"),            // 6: duplicada
            fila("80111222", "Sin", "Teléfono", null),                     // 7: incompleta
            fila("12AB", "Cédula", "Mala", "3000000001"),                  // 8: inválida
            fila(null, null, null, null),                                  // vacía: se ignora
            fila("80111223", "Teléfono", "Corto", "123"));                 // 10: inválida

        String token = cargar("clientes.xlsx", archivo).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalFilas").value(8)).andExpect(jsonPath("$.filaEncabezado").value(1))
            .andExpect(jsonPath("$.mapeo.cedula").value(0)).andExpect(jsonPath("$.mapeo.telefono").value(3))
            .andExpect(jsonPath("$.columnas[1].ejemplos[0]").value("Ana María"))
            .andReturn().getResponse().getContentAsString();
        token = JsonPath.read(token, "$.token");

        clasificar(token, MAPEO).andExpect(status().isOk()).andExpect(jsonPath("$.contadores.NUEVA").value(1))
            .andExpect(jsonPath("$.contadores.IGUAL").value(1)).andExpect(jsonPath("$.contadores.CON_CAMBIOS").value(2))
            .andExpect(jsonPath("$.contadores.DUPLICADA").value(1))
            .andExpect(jsonPath("$.contadores.INCOMPLETA").value(1))
            .andExpect(jsonPath("$.contadores.INVALIDA").value(2));
        filas(token, "CON_CAMBIOS").andExpect(jsonPath("$.elementos[0].cambios", hasSize(2)))
            .andExpect(jsonPath("$.elementos[0].cambios[1].actual").value("3001234567"))
            .andExpect(jsonPath("$.elementos[0].cambios[1].nuevo").value("3012223344"));
        filas(token, "DUPLICADA").andExpect(jsonPath("$.elementos[0].numero").value(6))
            .andExpect(jsonPath("$.elementos[0].motivo").value(containsString("fila 5")));
        filas(token, "INCOMPLETA").andExpect(jsonPath("$.elementos[0].motivo").value("Falta: el teléfono."));
        // Hasta aquí no se guardó nada.
        assertThat(contar("clientes")).isEqualTo(3);

        // Solo se acepta la fila 3.
        confirmar(token, false, 3).andExpect(status().isOk()).andExpect(jsonPath("$.creados").value(1))
            .andExpect(jsonPath("$.actualizados").value(1)).andExpect(jsonPath("$.omitidos").value(2))
            .andExpect(jsonPath("$.conError").value(4)).andExpect(jsonPath("$.omitidosPorCambio").value(0));
        assertThat(datos("1098765432")).isEqualTo("Ana|Gómez|3001234567");
        assertThat(datos("52876410")).isEqualTo("Luis|Peña Díaz|3109876543");
        assertThat(datos("79555444")).isEqualTo("Óscar Iván|Niño|6012345");
        assertThat(comoDueno().sql("SELECT importacion_id IS NOT NULL AND autoriza_datos_en IS NULL FROM clientes "
            + "WHERE cedula = '79555444'").query(Boolean.class).single()).isTrue();
        assertThat(acciones()).contains("CLIENTES_IMPORTADOS", "CLIENTE_EDITADO");
        assertThat(comoDueno().sql("SELECT entidad_id FROM auditoria WHERE accion = 'CLIENTE_EDITADO'")
            .query(Long.class).list()).containsExactly(luis).doesNotContain(ana);

        confirmar(token, true).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("IMPORTACION_YA_HECHA"));
        mvc.perform(get("/api/importaciones").session(admin)).andExpect(jsonPath("$.elementos", hasSize(1)))
            .andExpect(jsonPath("$.elementos[0].archivo").value("clientes.xlsx"))
            .andExpect(jsonPath("$.elementos[0].conError").value(4))
            .andExpect(jsonPath("$.elementos[0].usuario").value("Administradora de Prueba"));
        mvc.perform(get("/api/auditoria").session(admin).param("entidad", "IMPORTACION"))
            .andExpect(jsonPath("$.elementos[0].referencia").value("clientes.xlsx"));

        byte[] errores = mvc.perform(get("/api/importaciones/" + token + "/errores.xlsx").session(admin))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(errores))) {
            Sheet hoja = libro.getSheetAt(0);
            assertThat(hoja.getLastRowNum()).isEqualTo(4);
            assertThat(hoja.getRow(0).getCell(4).getStringCellValue()).isEqualTo("Motivo del error");
            assertThat(hoja.getRow(3).getCell(0).getStringCellValue()).isEqualTo("12AB");
            assertThat(hoja.getRow(3).getCell(5).getNumericCellValue()).isEqualTo(8);
        }
    }

    /** C-15: sin una decisión, ningún cliente existente cambia. */
    @Test
    void sinDecisionNoSobrescribeNada() throws Exception {
        cliente("1098765432", "Ana", "Gómez", "3001234567");
        cliente("52876410", "Luis", "Peña", "3109876543");
        byte[] archivo = libro(new XSSFWorkbook(), TITULOS, fila("1098765432", "Otra", "Persona", "3000000000"),
            fila("52876410", "Otro", "Señor", "3000000000"));
        String token = revisar(archivo);
        confirmar(token, false).andExpect(jsonPath("$.actualizados").value(0)).andExpect(jsonPath("$.omitidos").value(2));
        assertThat(datos("1098765432")).isEqualTo("Ana|Gómez|3001234567");
        assertThat(datos("52876410")).isEqualTo("Luis|Peña|3109876543");

        // Actualizar todas, menos la fila 2.
        confirmar(revisar(archivo), true, 2).andExpect(jsonPath("$.actualizados").value(1));
        assertThat(datos("1098765432")).isEqualTo("Ana|Gómez|3001234567");
        assertThat(datos("52876410")).isEqualTo("Otro|Señor|3000000000");
    }

    @Test
    void loQueCambioDespuesDeLaVistaPreviaNoSePisa() throws Exception {
        long ana = cliente("1098765432", "Ana", "Gómez", "3001234567");
        String token = revisar(libro(new XSSFWorkbook(), TITULOS, fila("1098765432", "Ana", "Gómez", "3009999999"),
            fila("79555444", "Óscar", "Niño", "3001112233")));
        // Mientras tanto, otra persona edita a Ana y registra a Óscar.
        comoDueno().sql("UPDATE clientes SET telefono = '3115550000', version = version + 1 WHERE id = ?").param(ana)
            .update();
        cliente("79555444", "Óscar Iván", "Niño", "3001112233");
        confirmar(token, true).andExpect(status().isOk()).andExpect(jsonPath("$.creados").value(0))
            .andExpect(jsonPath("$.actualizados").value(0)).andExpect(jsonPath("$.omitidos").value(2))
            .andExpect(jsonPath("$.omitidosPorCambio").value(2));
        assertThat(datos("1098765432")).isEqualTo("Ana|Gómez|3115550000");
        assertThat(datos("79555444")).isEqualTo("Óscar Iván|Niño|3001112233");
    }

    @Test
    void confirmarDosVecesALaVezImportaUnaSolaVez() throws Exception {
        String token = revisar(libro(new XSSFWorkbook(), TITULOS, fila("79555444", "Óscar", "Niño", "3001112233")));
        Callable<Integer> confirmar = () -> confirmar(token, false).andReturn().getResponse().getStatus();
        try (ExecutorService hilos = Executors.newFixedThreadPool(2)) {
            List<Integer> estados = new ArrayList<>();
            for (Future<Integer> f : hilos.invokeAll(List.of(confirmar, confirmar))) {
                estados.add(f.get());
            }
            assertThat(estados).containsExactlyInAnyOrder(200, 409);
        }
        assertThat(contar("importaciones")).isEqualTo(1);
    }

    @Test
    void leeXlsAntiguoVariasHojasTituloPrevioYAutorizacion() throws Exception {
        Workbook libro = new HSSFWorkbook();
        libro.createSheet("Portada");
        Sheet hoja = libro.createSheet("Datos 2026");
        escribir(hoja, 0, "Clientes de la tienda");
        escribir(hoja, 2, "Tel. celular", "Nombre", "Apellido", "N.º de cédula", "Autoriza datos");
        escribir(hoja, 3, 3001112233L, "Óscar", "Niño", 1098765432L, "Sí");
        escribir(hoja, 4, 3001112234L, "Eva", "Ruiz", 1098765433L, "No");
        libro.createSheet("Otra").createRow(0).createCell(0).setCellValue("x");
        String cuerpo = cargar("viejo.XLS", bytes(libro)).andExpect(status().isOk())
            .andExpect(jsonPath("$.hojas", hasSize(3))).andExpect(jsonPath("$.hoja").value("Datos 2026"))
            .andExpect(jsonPath("$.filaEncabezado").value(3)).andExpect(jsonPath("$.mapeo.cedula").value(3))
            .andExpect(jsonPath("$.mapeo.telefono").value(0)).andExpect(jsonPath("$.mapeo.autorizacion").value(4))
            .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(cuerpo, "$.token");
        clasificar(token, JsonPath.read(cuerpo, "$.mapeo")).andExpect(jsonPath("$.contadores.NUEVA").value(2));
        confirmar(token, false).andExpect(jsonPath("$.creados").value(2));
        assertThat(comoDueno().sql("SELECT cedula FROM clientes WHERE autoriza_datos_en IS NOT NULL")
            .query(String.class).list()).containsExactly("1098765432");

        // La relación elegida se recuerda aunque el título no sea conocido.
        byte[] raro = libro(new XSSFWorkbook(), new Object[] {"Dato A", "Dato B", "Dato C", "Dato D"},
            fila("80111222", "Luz", "Mora", "3001112235"));
        cargar("raro.xlsx", raro).andExpect(jsonPath("$.mapeo").isEmpty());
        confirmar(revisar(raro), false).andExpect(jsonPath("$.creados").value(1));
        cargar("raro.xlsx", raro).andExpect(jsonPath("$.mapeo.cedula").value(0))
            .andExpect(jsonPath("$.mapeo.telefono").value(3));

        cargar("viejo.xls", bytes(libro), "No existe").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.codigo").value("HOJA_NO_EXISTE"));
    }

    @Test
    void leeLosNumerosCompletosYNoEjecutaFormulas() throws Exception {
        XSSFWorkbook libro = new XSSFWorkbook();
        Sheet hoja = libro.createSheet();
        escribir(hoja, 0, TITULOS);
        escribir(hoja, 1, 1098765432L, "Ana", "Gómez", 3001234567L);
        CellStyle miles = libro.createCellStyle();
        miles.setDataFormat(libro.createDataFormat().getFormat("#,##0"));
        hoja.getRow(1).getCell(0).setCellStyle(miles);
        // Con decimales: no debe convertirse en otra cédula al quitar el punto.
        escribir(hoja, 2, 12345.6, "Eva", "Ruiz", "3001234568");
        // Fórmula con un resultado guardado que no coincide con lo que daría al calcularla.
        escribir(hoja, 3, "80111222", "Luz", "Mora", "3001234569");
        Cell formula = hoja.getRow(3).createCell(1, CellType.FORMULA);
        formula.setCellFormula("CONCATENATE(\"Calculado\",\"!\")");
        formula.setCellValue("Guardado");
        String token = revisar(bytes(libro));
        filas(token, "NUEVA").andExpect(jsonPath("$.elementos", hasSize(2)))
            .andExpect(jsonPath("$.elementos[0].cedula").value("1098765432"))
            .andExpect(jsonPath("$.elementos[0].telefono").value("3001234567"))
            .andExpect(jsonPath("$.elementos[1].nombres").value("Guardado"));
        filas(token, "INVALIDA").andExpect(jsonPath("$.elementos[0].cedula").value("12345,6"));
    }

    /** C-16: archivos maliciosos, dañados o demasiado grandes. */
    @Test
    void rechazaArchivosDanadosFalsosConClaveOEnormes() throws Exception {
        byte[] bueno = libro(new XSSFWorkbook(), TITULOS, fila("79555444", "Óscar", "Niño", "3001112233"));
        rechaza("foto.xlsx", "%PDF-1.7 no es un Excel".getBytes(StandardCharsets.UTF_8), 400, "ARCHIVO_INVALIDO");
        rechaza("clientes.csv", bueno, 400, "ARCHIVO_INVALIDO");
        rechaza("cortado.xlsx", java.util.Arrays.copyOf(bueno, bueno.length / 2), 400, "ARCHIVO_INVALIDO");
        rechaza("vacio.xlsx", new byte[0], 400, "VALIDACION");
        rechaza("grande.xlsx", new byte[(int) ImportacionService.TAMANO_MAXIMO + 1], 413, "ARCHIVO_GRANDE");
        rechaza("solo-titulos.xlsx", libro(new XSSFWorkbook(), TITULOS), 400, "ARCHIVO_SIN_FILAS");
        // Hoja que descomprimida ocuparía 300 MB y pesa menos de 1 MB.
        rechaza("bomba.xlsx", conHoja(bueno, null), 400, "ARCHIVO_INVALIDO");
        // Entidad externa: intenta leer un archivo del equipo.
        rechaza("xxe.xlsx", conHoja(bueno, """
            <?xml version="1.0"?><!DOCTYPE x [<!ENTITY e SYSTEM "file:///C:/Windows/win.ini">]>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
            <row r="1"><c r="A1" t="inlineStr"><is><t>&e;</t></is></c></row></sheetData></worksheet>"""), 400,
            "ARCHIVO_INVALIDO");

        Workbook conClave = new HSSFWorkbook();
        escribir(conClave.createSheet(), 0, TITULOS);
        Biff8EncryptionKey.setCurrentUserPassword("secreta");
        byte[] protegido;
        try {
            protegido = bytes(conClave);
        } finally {
            Biff8EncryptionKey.setCurrentUserPassword(null);
        }
        rechaza("clave.xls", protegido, 400, "ARCHIVO_CON_CLAVE");
    }

    /** RN-IMP-03 y RNF-12: el máximo permitido se importa en segundos; una fila más se rechaza. */
    @Test
    void importaCincuentaMilFilasYRechazaUnaMas() throws Exception {
        long inicio = System.nanoTime();
        String token = revisar(enorme(50_000));
        long revisado = System.nanoTime();
        confirmar(token, false).andExpect(status().isOk()).andExpect(jsonPath("$.creados").value(50_000));
        long guardado = System.nanoTime();
        String repetido = revisar(enorme(50_000));
        filas(repetido, "IGUAL").andExpect(jsonPath("$.totalElementos").value(50_000));
        System.out.printf("50 000 filas: crear, leer y revisar %d ms; guardar %d ms%n",
            Duration.ofNanos(revisado - inicio).toMillis(), Duration.ofNanos(guardado - revisado).toMillis());
        assertThat(contar("clientes")).isEqualTo(50_000);
        rechaza("demasiadas.xlsx", enorme(50_001), 400, "DEMASIADAS_FILAS");
    }

    @Test
    void validaLasColumnasYLaVigenciaDelAnalisis() throws Exception {
        byte[] archivo = libro(new XSSFWorkbook(), TITULOS, fila("79555444", "Óscar", "Niño", "3001112233"));
        String token = JsonPath.read(cargar("a.xlsx", archivo).andReturn().getResponse().getContentAsString(), "$.token");
        confirmar(token, false).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("FALTAN_COLUMNAS"));
        clasificar(token, Map.of("cedula", 0, "nombres", 1, "apellidos", 1)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores", hasSize(2)));
        clasificar(token, Map.of("cedula", 0, "nombres", 1, "apellidos", 2, "telefono", 99))
            .andExpect(status().isBadRequest());
        clasificar(token, MAPEO).andExpect(status().isOk());

        // Otro administrador no puede usar el análisis ajeno, ni el dueño después de 30 minutos.
        MockHttpSession otra = crearUsuario(admin, "admin2", "ADM");
        mvc.perform(get("/api/importaciones/" + token + "/filas").param("estado", "NUEVA").session(otra))
            .andExpect(status().isGone());
        reloj.fijar(INICIO.plus(Duration.ofMinutes(30)));
        confirmar(token, false).andExpect(status().isGone()).andExpect(jsonPath("$.codigo").value("ANALISIS_VENCIDO"));
        assertThat(contar("clientes")).isZero();
    }

    /** El Excel del negocio: tres columnas, con el nombre completo en una. */
    @Test
    void importaElNombreCompletoEnUnaColumna() throws Exception {
        cliente("1098765432", "Ana María Gómez", "Ruiz", "3001234567");   // dividido a mano, distinto de la propuesta
        cliente("52876410", "Luis", "Peña", "3109876543");
        byte[] archivo = libro(new XSSFWorkbook(), new Object[] {"Nombre", "Cedula", "CEL"},
            fila("Ana María Gómez Ruiz", 1098765432L, 3001234567L),
            fila("Luis Peña Díaz", 52876410, 3109876543L),
            fila("Juan Carlos Pérez Rojas", "79.555.444", "300 111 2233"),
            fila("Cher", 80111222, 3001112234L));
        String cuerpo = cargar("negocio.xlsx", archivo).andExpect(status().isOk())
            .andExpect(jsonPath("$.mapeo.nombreCompleto").value(0)).andExpect(jsonPath("$.mapeo.cedula").value(1))
            .andExpect(jsonPath("$.mapeo.telefono").value(2)).andExpect(jsonPath("$.mapeo.nombres").doesNotExist())
            .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(cuerpo, "$.token");
        clasificar(token, Map.of("nombreCompleto", 0, "apellidos", 0, "cedula", 1, "telefono", 2))
            .andExpect(status().isBadRequest());

        clasificar(token, JsonPath.read(cuerpo, "$.mapeo")).andExpect(status().isOk())
            .andExpect(jsonPath("$.contadores.IGUAL").value(1)).andExpect(jsonPath("$.contadores.CON_CAMBIOS").value(1))
            .andExpect(jsonPath("$.contadores.NUEVA").value(1)).andExpect(jsonPath("$.contadores.INCOMPLETA").value(1));
        filas(token, "CON_CAMBIOS").andExpect(jsonPath("$.elementos[0].cambios", hasSize(1)))
            .andExpect(jsonPath("$.elementos[0].cambios[0].nuevo").value("Peña Díaz"));
        filas(token, "INCOMPLETA").andExpect(jsonPath("$.elementos[0].motivo").value("Falta: los apellidos."));
        confirmar(token, false).andExpect(jsonPath("$.creados").value(1));
        assertThat(datos("79555444")).isEqualTo("Juan Carlos|Pérez Rojas|3001112233");
        assertThat(datos("1098765432")).isEqualTo("Ana María Gómez|Ruiz|3001234567");
        cargar("negocio.xlsx", archivo).andExpect(jsonPath("$.mapeo.nombreCompleto").value(0));
    }

    /** C-17: todos los endpoints son solo del administrador. */
    @Test
    void elOperadorNoPuedeImportar() throws Exception {
        MockHttpSession ope = crearUsuario(admin, "caja", "OPE");
        mvc.perform(multipart("/api/importaciones/analizar").file(new MockMultipartFile("archivo", "a.xlsx", null,
            new byte[] {1})).session(ope).with(csrf())).andExpect(status().isForbidden());
        for (String ruta : List.of("/api/importaciones", "/api/importaciones/x/filas?estado=NUEVA",
                "/api/importaciones/x/errores.xlsx")) {
            mvc.perform(get(ruta).session(ope)).andExpect(status().isForbidden());
        }
        enviar(ope, "/api/importaciones/x/columnas", Map.of("mapeo", MAPEO)).andExpect(status().isForbidden());
        enviar(ope, "/api/importaciones/x/confirmar", Map.of("actualizarTodas", true)).andExpect(status().isForbidden());
    }

    // ───────────── apoyo ─────────────

    private ResultActions enviar(MockHttpSession sesion, String ruta, Object cuerpo) throws Exception {
        return mvc.perform(post(ruta).session(sesion).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
    }

    private ResultActions cargar(String nombre, byte[] contenido) throws Exception {
        return cargar(nombre, contenido, null);
    }

    private ResultActions cargar(String nombre, byte[] contenido, String hoja) throws Exception {
        var peticion = multipart("/api/importaciones/analizar")
            .file(new MockMultipartFile("archivo", nombre, null, contenido));
        if (hoja != null) {
            peticion.param("hoja", hoja);
        }
        return mvc.perform(peticion.session(admin).with(csrf()));
    }

    private void rechaza(String nombre, byte[] contenido, int estado, String codigo) throws Exception {
        cargar(nombre, contenido).andExpect(status().is(estado)).andExpect(jsonPath("$.codigo").value(codigo));
    }

    private ResultActions clasificar(String token, Map<String, Integer> mapeo) throws Exception {
        return enviar(admin, "/api/importaciones/" + token + "/columnas", Map.of("mapeo", mapeo));
    }

    /** Carga y clasifica con la relación habitual. */
    private String revisar(byte[] archivo) throws Exception {
        String token = JsonPath.read(cargar("clientes.xlsx", archivo).andExpect(status().isOk()).andReturn()
            .getResponse().getContentAsString(), "$.token");
        clasificar(token, MAPEO).andExpect(status().isOk());
        return token;
    }

    private ResultActions filas(String token, String estado) throws Exception {
        return mvc.perform(get("/api/importaciones/" + token + "/filas").param("estado", estado).session(admin))
            .andExpect(status().isOk());
    }

    private ResultActions confirmar(String token, boolean todas, Integer... excepciones) throws Exception {
        return enviar(admin, "/api/importaciones/" + token + "/confirmar",
            Map.of("actualizarTodas", todas, "excepciones", List.of(excepciones)));
    }

    private long cliente(String cedula, String nombres, String apellidos, String telefono) throws Exception {
        return ((Number) JsonPath.read(enviar(admin, "/api/clientes", Map.of("cedula", cedula, "nombres", nombres,
            "apellidos", apellidos, "telefono", telefono, "autorizaDatos", true)).andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private static String datos(String cedula) {
        return comoDueno().sql("SELECT nombres || '|' || apellidos || '|' || telefono FROM clientes WHERE cedula = ?")
            .param(cedula).query(String.class).single();
    }

    private static long contar(String tabla) {
        return comoDueno().sql("SELECT count(*) FROM " + tabla).query(Long.class).single();
    }

    private static Object[] fila(Object... celdas) {
        return celdas;
    }

    private static byte[] libro(Workbook libro, Object[] titulos, Object[]... filas) throws IOException {
        Sheet hoja = libro.createSheet("Clientes");
        escribir(hoja, 0, titulos);
        for (int i = 0; i < filas.length; i++) {
            escribir(hoja, i + 1, filas[i]);
        }
        return bytes(libro);
    }

    private static void escribir(Sheet hoja, int numero, Object... celdas) {
        Row fila = hoja.createRow(numero);
        for (int i = 0; i < celdas.length; i++) {
            if (celdas[i] instanceof Number n) {
                fila.createCell(i).setCellValue(n.doubleValue());
            } else if (celdas[i] != null) {
                fila.createCell(i).setCellValue(celdas[i].toString());
            }
        }
    }

    private static byte[] bytes(Workbook libro) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        libro.write(salida);
        return salida.toByteArray();
    }

    private static byte[] enorme(int filas) throws IOException {
        try (SXSSFWorkbook libro = new SXSSFWorkbook(100)) {
            Sheet hoja = libro.createSheet("Clientes");
            escribir(hoja, 0, TITULOS);
            for (int i = 0; i < filas; i++) {
                escribir(hoja, i + 1, 10_000_000 + i, "Nombre " + i, "Apellido " + i % 997, 3_000_000_000L + i);
            }
            return bytes(libro);
        }
    }

    /** Copia el libro cambiando el XML de la hoja; {@code null} escribe 300 MB de ceros comprimidos. */
    private static byte[] conHoja(byte[] libro, String xml) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try (ZipInputStream entrada = new ZipInputStream(new ByteArrayInputStream(libro));
             ZipOutputStream zip = new ZipOutputStream(salida)) {
            for (ZipEntry parte = entrada.getNextEntry(); parte != null; parte = entrada.getNextEntry()) {
                zip.putNextEntry(new ZipEntry(parte.getName()));
                if (!parte.getName().endsWith("sheet1.xml")) {
                    copiar(entrada, zip);
                } else if (xml != null) {
                    zip.write(xml.getBytes(StandardCharsets.UTF_8));
                } else {
                    zip.write(("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                        + "<sheetData><row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>").getBytes(StandardCharsets.UTF_8));
                    byte[] bloque = "0".repeat(1024 * 1024).getBytes(StandardCharsets.UTF_8);
                    for (int i = 0; i < 300; i++) {
                        zip.write(bloque);
                    }
                    zip.write("</t></is></c></row></sheetData></worksheet>".getBytes(StandardCharsets.UTF_8));
                }
            }
        }
        return salida.toByteArray();
    }

    private static void copiar(InputStream desde, ZipOutputStream hacia) throws IOException {
        desde.transferTo(hacia);
    }
}
