package com.tiqueo.configuracion;

import static com.tiqueo.soporte.CsrfComoAngular.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tiqueo.compartido.Mantenimiento;
import com.tiqueo.configuracion.infra.HerramientasPostgres;
import com.tiqueo.configuracion.infra.HerramientasPostgres.FalloPostgres;
import com.tiqueo.firma.FirmaService;
import com.tiqueo.soporte.PruebaIntegracion;
import com.tiqueo.soporte.UsbPrueba;

import tools.jackson.databind.json.JsonMapper;

/** F11 · Respaldos, copia a USB y restauración con pg_dump, pg_restore y psql reales (C-21, RF-CFG-02 a 05). */
class RespaldosApiTest extends PruebaIntegracion {

    private static final String PRIMERO = "tiqueo_20261219_1000.dump";

    @Autowired
    private RespaldosService respaldos;

    @Autowired
    private HerramientasPostgres postgres;

    @Autowired
    private Mantenimiento mantenimiento;

    @Autowired
    private Flyway flyway;

    @Autowired
    private UsbPrueba usb;

    @Autowired
    private FirmaService firma;

    @Autowired
    private JsonMapper json;

    private MockHttpSession admin;

    @BeforeEach
    void preparar() throws Exception {
        usb.desconectar();
        for (Path archivo : archivos()) {
            Files.delete(archivo);
        }
        admin = crearAdmin();
    }

    @Test
    void unRespaldoSeRestauraEnUnaBaseLimpiaYSusQrSiguenSiendoValidos() throws Exception {
        long entrega = entregarCincoBoletas();
        String qr = qr(entrega);
        respaldar().andExpect(status().isCreated()).andExpect(jsonPath("$.archivo").value(PRIMERO));

        // Instalación nueva: sin datos, con otro administrador y con otra clave de firma.
        limpiar();
        MockHttpSession otro = primerAdministrador("nueva");
        verificar(otro, qr).andExpect(jsonPath("$.motivo").value("FIRMA_INVALIDA"));
        comoDueno().sql("INSERT INTO configuracion (clave, valor_texto) VALUES ('acceso_red', 'true')").update();

        String previo = JsonPath.read(restaurar(otro, PRIMERO, "RESTAURAR").andExpect(status().isOk()).andReturn()
            .getResponse().getContentAsString(), "$.previo");
        assertThat(previo).isEqualTo("tiqueo_20261219_1000_previo.dump");

        // La sesión anterior se cerró y se entra con el usuario del respaldo.
        mvc.perform(get("/api/respaldos").session(otro)).andExpect(status().isUnauthorized());
        MockHttpSession restaurado = sesionDe(mvc.perform(login("admin", PASSWORD_ADMIN)).andExpect(status().isOk())
            .andReturn());
        verificar(restaurado, qr).andExpect(jsonPath("$.motivo").value("VALIDA"))
            .andExpect(jsonPath("$.boleta.cliente").value("Íñigo Muñoz Peña"));
        assertThat(contar("boletas")).isEqualTo(5);
        assertThat(contar("usuarios")).isEqualTo(1);
        // El acceso desde la red es de este equipo, no del respaldo (D-37).
        assertThat(comoDueno().sql("SELECT valor_texto FROM configuracion WHERE clave = 'acceso_red'")
            .query(String.class).single()).isEqualTo("true");
        assertThat(comoDueno().sql("SELECT detalle->>'usuario' FROM auditoria WHERE accion = 'RESPALDO_RESTAURADO'")
            .query(String.class).single()).isEqualTo("nueva");

        // La numeración sigue donde iba y los permisos limitados se conservan (D-32).
        assertThat(comoDueno().sql("SELECT ultimo_numero FROM rifas").query(Integer.class).single()).isEqualTo(5);
        assertThat(comoDueno().sql("SELECT has_table_privilege('tiqueo_app', 'auditoria', 'DELETE')")
            .query(Boolean.class).single()).isFalse();
        assertThat(comoDueno().sql("SELECT has_table_privilege('tiqueo_app', 'boletas', 'INSERT')")
            .query(Boolean.class).single()).isTrue();

        // Lo restaurado se puede volver a respaldar y restaurar, también hacia los datos previos.
        restaurar(restaurado, previo, "RESTAURAR").andExpect(status().isOk());
        assertThat(contar("boletas")).isZero();
        mvc.perform(login("nueva", PASSWORD_ADMIN)).andExpect(status().isOk());
    }

    @Test
    void unRespaldoDeUnaVersionAnteriorSePoneAlDia() throws Exception {
        deshacerUltimasMigraciones();
        try {
            // En este respaldo quedó un índice de la V8: la migración falla y Tiqueo vuelve a los datos que tenía.
            respaldar().andExpect(status().isCreated());
            comoDueno().sql("DROP INDEX ix_trabajos_fallidos").update();
            flyway.migrate();
            restaurar(admin, PRIMERO, "RESTAURAR").andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("RESTAURACION_FALLIDA"));
            assertThat(contar("usuarios")).isEqualTo(1);
            MockHttpSession sesion = sesionDe(mvc.perform(login("admin", PASSWORD_ADMIN)).andExpect(status().isOk())
                .andReturn());

            deshacerUltimasMigraciones();
            comoDueno().sql("DROP INDEX ix_trabajos_fallidos").update();
            enviar(sesion, "/api/respaldos", Map.of()).andExpect(status().isCreated());
            flyway.migrate();
            restaurar(sesion, "tiqueo_20261219_1000_2.dump", "RESTAURAR").andExpect(status().isOk());
            // Tiqueo vuelve a registrar el agente de impresión de este equipo.
            assertThat(contar("estaciones_impresion")).isEqualTo(1);
        } finally {
            // Si algo falla, las demás pruebas necesitan el esquema completo.
            deshacerUltimasMigraciones();
            comoDueno().sql("DROP INDEX IF EXISTS ix_trabajos_fallidos").update();
            flyway.migrate();
        }
    }

    /** Vuelve a la V7. Al agregar una migración, esta prueba debe deshacer también la nueva. */
    private static void deshacerUltimasMigraciones() {
        comoDueno().sql("ALTER TABLE trabajos_impresion DROP CONSTRAINT IF EXISTS fk_trabajos_estacion").update();
        comoDueno().sql("DROP TABLE IF EXISTS estaciones_impresion").update();
        comoDueno().sql("ALTER TABLE premios DROP COLUMN IF EXISTS imagen").update();
        comoDueno().sql("DELETE FROM flyway_schema_history WHERE version IN ('8', '9')").update();
    }

    @Test
    void rechazaUnRespaldoDeUnaVersionMasNueva() throws Exception {
        comoDueno().sql("INSERT INTO flyway_schema_history SELECT 999, '999', description, type, script, checksum, "
            + "installed_by, installed_on, execution_time, success FROM flyway_schema_history WHERE version = '1'").update();
        try {
            respaldar().andExpect(status().isCreated());
        } finally {
            comoDueno().sql("DELETE FROM flyway_schema_history WHERE installed_rank = 999").update();
        }
        restaurar(admin, PRIMERO, "RESTAURAR").andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("RESPALDO_MAS_NUEVO"));
        mvc.perform(get("/api/respaldos").session(admin)).andExpect(status().isOk());
    }

    @Test
    void unRespaldoCortadoNuncaCambiaLosDatos() throws Exception {
        entregarCincoBoletas();
        respaldar().andExpect(status().isCreated());
        Path archivo = RESPALDOS.resolve(PRIMERO);
        byte[] completo = Files.readAllBytes(archivo);
        Files.write(archivo, Arrays.copyOf(completo, completo.length * 3 / 4));

        restaurar(admin, PRIMERO, "RESTAURAR").andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("RESPALDO_DANADO"));
        // Aunque se saltara la comprobación, la transacción no se confirma.
        assertThatThrownBy(() -> postgres.restaurar(archivo)).isInstanceOf(FalloPostgres.class);
        assertThat(contar("boletas")).isEqualTo(5);
        mvc.perform(get("/api/respaldos").session(admin)).andExpect(status().isOk());

        Files.writeString(archivo, "no es un respaldo");
        restaurar(admin, PRIMERO, "RESTAURAR").andExpect(jsonPath("$.codigo").value("RESPALDO_DANADO"));
        restaurar(admin, PRIMERO, "restaurar").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores[0].campo").value("confirmacion"));
        restaurar(admin, "otro.dump", "RESTAURAR").andExpect(status().isNotFound());
    }

    @Test
    void elRespaldoDiarioSeHaceUnaVezYTambienSiElEquipoEstuvoApagado() throws Exception {
        // 10:00 en Colombia: ya pasaron las 08:00 y no hay ninguno. El previo de una restauración no cuenta.
        Path previo = Files.createFile(RESPALDOS.resolve("tiqueo_20261219_0900_previo.dump"));
        respaldos.respaldarSiCorresponde();
        respaldos.respaldarSiCorresponde();
        Files.delete(previo);
        assertThat(archivos()).hasSize(1);
        reloj.adelantar(Duration.ofHours(21));
        respaldos.respaldarSiCorresponde();
        assertThat(archivos()).as("07:00 del día siguiente").hasSize(1);
        reloj.adelantar(Duration.ofHours(5));
        respaldos.respaldarSiCorresponde();
        assertThat(archivos()).as("encendido a las 12:00").hasSize(2);
        assertThat(comoDueno().sql("SELECT count(*) FROM auditoria WHERE accion = 'RESPALDO_CREADO' "
            + "AND usuario_id IS NULL").query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void unaFallaSeAvisaYSeReintentaUnaHoraDespues(@TempDir Path temporal) throws Exception {
        Path carpeta = temporal.resolve("respaldos");
        programar(carpeta.toString(), "09:30").andExpect(status().isOk()).andExpect(jsonPath("$.hora").value("09:30:00"));
        // La carpeta desaparece y en su lugar hay un archivo: no se puede escribir.
        Files.delete(carpeta);
        Files.createFile(carpeta);
        respaldos.respaldarSiCorresponde();
        aviso().andExpect(jsonPath("$.falla.mensaje").isNotEmpty());
        assertThat(acciones()).contains("RESPALDO_FALLIDO");

        Files.delete(carpeta);
        respaldos.respaldarSiCorresponde();
        aviso().andExpect(jsonPath("$.falla").isNotEmpty());
        reloj.adelantar(Duration.ofMinutes(61));
        respaldos.respaldarSiCorresponde();
        aviso().andExpect(jsonPath("$.falla").isEmpty());
        try (Stream<Path> hechos = Files.list(carpeta)) {
            assertThat(hechos).hasSize(1);
        }
    }

    @Test
    void validaLaProgramacion() throws Exception {
        programar("respaldos", "25:00").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores", hasSize(2)));
        programar(null, null).andExpect(status().isBadRequest());
    }

    @Test
    void copiaAUnaMemoriaUsbYCompruebaLaCopia(@TempDir Path memoria) throws Exception {
        respaldar().andExpect(status().isCreated());
        copiar(memoria).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("UNIDAD_NO_DISPONIBLE"));
        usb.conectar(memoria, 10);
        copiar(memoria).andExpect(jsonPath("$.codigo").value("USB_SIN_ESPACIO"));
        usb.conectar(memoria, Long.MAX_VALUE);
        mvc.perform(get("/api/respaldos/unidades").session(admin)).andExpect(jsonPath("$", hasSize(1)));
        copiar(memoria).andExpect(status().isOk());
        // Copiar dos veces reemplaza la copia anterior.
        copiar(memoria).andExpect(status().isOk());
        assertThat(memoria.resolve(PRIMERO)).hasSameBinaryContentAs(RESPALDOS.resolve(PRIMERO));
        try (Stream<Path> copiados = Files.list(memoria)) {
            assertThat(copiados).hasSize(1);
        }
    }

    @Test
    void duranteElMantenimientoSeRechazanLasDemasPeticiones() {
        mantenimiento.ejecutar(() -> {
            try {
                mvc.perform(get("/api/auth/estado")).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.codigo").value("MANTENIMIENTO"));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        assertThatThrownBy(() -> mantenimiento.ejecutar(() -> {
            throw new IllegalStateException("falla");
        })).hasMessage("falla");
        assertThat(mantenimiento.entrar()).isTrue();
        mantenimiento.salir();
    }

    @Test
    void soloElAdministradorManejaLosRespaldos() throws Exception {
        respaldar().andExpect(status().isCreated());
        MockHttpSession operador = crearUsuario(admin, "operador1", "OPE");
        for (String ruta : List.of("", "/aviso", "/unidades")) {
            mvc.perform(get("/api/respaldos" + ruta).session(operador)).andExpect(status().isForbidden());
        }
        enviar(operador, "/api/respaldos", Map.of()).andExpect(status().isForbidden());
        enviar(operador, "/api/respaldos/" + PRIMERO + "/copiar-usb", Map.of("unidad", "E:\\"))
            .andExpect(status().isForbidden());
        restaurar(operador, PRIMERO, "RESTAURAR").andExpect(status().isForbidden());
    }

    // ───────────── apoyo ─────────────

    private long entregarCincoBoletas() throws Exception {
        long cliente = id(enviar(admin, "/api/clientes", Map.of("cedula", "1098765432", "nombres", "Íñigo",
            "apellidos", "Muñoz Peña", "telefono", "3001234567", "autorizaDatos", true)));
        long rifa = id(enviar(admin, "/api/rifas", Map.of("nombre", "Rifa de prueba", "fechaSorteo", "2027-01-30")));
        enviar(admin, "/api/rifas/" + rifa + "/premios", Map.of("nombre", "Televisor")).andExpect(status().isCreated());
        long premio = comoDueno().sql("SELECT id FROM premios").query(Long.class).single();
        int version = comoDueno().sql("SELECT version FROM rifas").query(Integer.class).single();
        enviar(admin, "/api/rifas/" + rifa + "/estado", Map.of("estado", "ACTIVA", "version", version))
            .andExpect(status().isOk());
        return id(enviar(admin, "/api/entregas",
            Map.of("rifaId", rifa, "premioId", premio, "clienteId", cliente, "cantidad", 5)));
    }

    private String qr(long entrega) throws Exception {
        String detalle = mvc.perform(get("/api/entregas/" + entrega).session(admin)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return JsonPath.read(detalle, "$.boletas[0].qr");
    }

    private MockHttpSession primerAdministrador(String usuario) throws Exception {
        return sesionDe(mvc.perform(post("/api/auth/configuracion-inicial").with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("usuario", usuario,
                "nombreCompleto", "Otra Administradora", "password", PASSWORD_ADMIN))))
            .andExpect(status().isCreated()).andReturn());
    }

    /** Vacía la base y crea una clave de firma distinta con el mismo identificador. */
    private void limpiar() {
        String[] tablas = {"auditoria", "trabajos_impresion", "ganadores", "anulaciones", "boletas", "entregas",
            "premios", "rifas", "clientes", "usuarios"};
        for (String tabla : tablas) {
            comoDueno().sql("DELETE FROM " + tabla).update();
        }
        comoDueno().sql("UPDATE claves_firma SET clave = decode(repeat('ab', 32), 'hex')").update();
        ReflectionTestUtils.invokeMethod(firma, "olvidarClaves");
    }

    private ResultActions respaldar() throws Exception {
        return enviar(admin, "/api/respaldos", Map.of());
    }

    private ResultActions restaurar(MockHttpSession sesion, String archivo, String confirmacion) throws Exception {
        return enviar(sesion, "/api/respaldos/" + archivo + "/restaurar", Map.of("confirmacion", confirmacion));
    }

    private ResultActions copiar(Path unidad) throws Exception {
        return enviar(admin, "/api/respaldos/" + PRIMERO + "/copiar-usb", Map.of("unidad", unidad.toString()));
    }

    private ResultActions verificar(MockHttpSession sesion, String qr) throws Exception {
        return enviar(sesion, "/api/boletas/verificar", Map.of("qr", qr)).andExpect(status().isOk());
    }

    private ResultActions aviso() throws Exception {
        return mvc.perform(get("/api/respaldos/aviso").session(admin)).andExpect(status().isOk());
    }

    private ResultActions programar(String carpeta, String hora) throws Exception {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("carpeta", carpeta);
        cuerpo.put("hora", hora);
        return mvc.perform(put("/api/respaldos/programacion").session(admin).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
    }

    private ResultActions enviar(MockHttpSession sesion, String ruta, Map<String, ?> cuerpo) throws Exception {
        return mvc.perform(post(ruta).session(sesion).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
    }

    private static long id(ResultActions respuesta) throws Exception {
        return JsonPath.<Number>read(respuesta.andExpect(status().isCreated()).andReturn().getResponse()
            .getContentAsString(), "$.id").longValue();
    }

    private static int contar(String tabla) {
        return comoDueno().sql("SELECT count(*) FROM " + tabla).query(Integer.class).single();
    }

    private static List<Path> archivos() throws IOException {
        try (Stream<Path> todos = Files.list(RESPALDOS)) {
            return todos.toList();
        }
    }
}
