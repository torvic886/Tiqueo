package com.tiqueo.configuracion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.jayway.jsonpath.JsonPath;
import com.tiqueo.soporte.PruebaIntegracion;
import com.tiqueo.soporte.RedPrueba;

/** F12 · Acceso desde celulares por HTTPS, con el servidor y los certificados reales (RF-CFG-08, D-37). */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class AccesoRedApiTest extends PruebaIntegracion {

    private static final Path CARPETA = temporal();
    private static final int PUERTO = puertoLibre();

    @DynamicPropertySource
    static void red(DynamicPropertyRegistry registro) {
        registro.add("tiqueo.acceso.puerto", () -> PUERTO);
        registro.add("tiqueo.acceso.carpeta", () -> CARPETA.resolve("certificados").toString());
        registro.add("tiqueo.web.paginas", () -> CARPETA.toUri().toString());
    }

    @LocalServerPort
    private int local;
    @Autowired
    private RedPrueba red;
    @Autowired
    private AccesoRedService acceso;

    /** Navegador del PC, por http://localhost. */
    private final HttpClient pc = HttpClient.newHttpClient();
    private String cookies;
    private String csrf;

    private static Path temporal() {
        try {
            Path carpeta = Files.createTempDirectory("tiqueo-acceso");
            Files.writeString(carpeta.resolve("index.html"), "<tq-root></tq-root>");
            Files.writeString(carpeta.resolve("main-ABC123.js"), "1");
            return carpeta;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int puertoLibre() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @BeforeEach
    void entrar() throws Exception {
        red.fijar("192.168.1.50");
        crearAdmin();
        iniciar("admin", PASSWORD_ADMIN);
    }

    @AfterEach
    void apagar() {
        comoDueno().sql("DELETE FROM configuracion WHERE clave = 'acceso_red'").update();
        acceso.revisar();
    }

    @Test
    void apagadoNoEscuchaYEncendidoAtiendePorHttpsConCertificadoPropio() throws Exception {
        assertThat((Boolean) leer(pedir("GET", "/api/acceso", null), "$.activo")).isFalse();
        assertThatThrownBy(() -> new Socket("127.0.0.1", PUERTO).close()).isInstanceOf(IOException.class);

        HttpResponse<String> encendido = pedir("PUT", "/api/acceso", "{\"activo\":true}");
        assertThat(encendido.statusCode()).isEqualTo(200);
        assertThat((String) leer(encendido, "$.url")).isEqualTo("https://192.168.1.50:" + PUERTO);
        assertThat((String) leer(encendido, "$.urlNombre")).isEqualTo("https://caja.local:" + PUERTO);
        assertThat((String) leer(encendido, "$.huella")).matches("([0-9A-F]{2}:){31}[0-9A-F]{2}");

        X509Certificate autoridad = descargarAutoridad();
        assertThat(autoridad.getBasicConstraints()).isZero();
        // Solo sirve para esta red: ni otra dirección ni sin instalar la autoridad.
        assertThat(celular(autoridad, "192.168.1.50", "GET /api/auth/estado")).startsWith("HTTP/1.1 200");
        assertThat(celular(autoridad, "caja.local", "GET /api/auth/estado")).startsWith("HTTP/1.1 200");
        assertThatThrownBy(() -> celular(autoridad, "192.168.1.51", "GET /")).isInstanceOf(SSLException.class);
        assertThatThrownBy(() -> celular(null, "192.168.1.50", "GET /")).isInstanceOf(SSLException.class);

        assertThat(pedir("PUT", "/api/acceso", "{\"activo\":false}").statusCode()).isEqualTo(200);
        assertThatThrownBy(() -> new Socket("127.0.0.1", PUERTO).close()).isInstanceOf(IOException.class);
        assertThat(acciones()).containsSubsequence("ACCESO_RED_ACTIVADO", "ACCESO_RED_DESACTIVADO");
    }

    @Test
    void porHttpsLasCookiesSonSegurasYLosDatosPidenSesion() throws Exception {
        pedir("PUT", "/api/acceso", "{\"activo\":true}");
        X509Certificate autoridad = descargarAutoridad();
        String estado = celular(autoridad, "192.168.1.50", "GET /api/auth/estado");
        Matcher token = Pattern.compile("(?i)Set-Cookie: XSRF-TOKEN=([^;]+);.*Secure").matcher(estado);
        assertThat(token.find()).isTrue();
        assertThat(estado).doesNotContain("Strict-Transport-Security");

        String cuerpo = "{\"usuario\":\"admin\",\"password\":\"" + PASSWORD_ADMIN + "\"}";
        String entrada = celular(autoridad, "192.168.1.50", "POST /api/auth/login",
            "Cookie: XSRF-TOKEN=" + token.group(1), "X-XSRF-TOKEN: " + token.group(1),
            "Content-Type: application/json", "Content-Length: " + cuerpo.length(), "", cuerpo);
        assertThat(entrada).startsWith("HTTP/1.1 200")
            .containsPattern("(?i)Set-Cookie: TIQUEO_SESION=[^\\r\\n]*Secure[^\\r\\n]*HttpOnly[^\\r\\n]*SameSite=Strict");
        assertThat(celular(autoridad, "192.168.1.50", "GET /api/clientes")).startsWith("HTTP/1.1 401");
    }

    @Test
    void siCambiaLaDireccionSigueSirviendoLaMismaAutoridad() throws Exception {
        pedir("PUT", "/api/acceso", "{\"activo\":true}");
        X509Certificate autoridad = descargarAutoridad();
        red.fijar("10.0.0.7");
        acceso.revisar();
        assertThat(celular(autoridad, "10.0.0.7", "GET /")).startsWith("HTTP/1.1 200");
        assertThatThrownBy(() -> celular(autoridad, "192.168.1.50", "GET /")).isInstanceOf(SSLException.class);

        // Sin red se conserva lo que había; al volver la dirección no hace falta reinstalar nada.
        red.fijar();
        acceso.revisar();
        assertThat(celular(autoridad, "10.0.0.7", "GET /")).startsWith("HTTP/1.1 200");
    }

    @Test
    void avisaSiNoHayRedOElPuertoEstaOcupadoYQuedaApagado() throws Exception {
        red.fijar();
        HttpResponse<String> sinRed = pedir("PUT", "/api/acceso", "{\"activo\":true}");
        assertThat(sinRed.statusCode()).isEqualTo(409);
        assertThat((String) leer(sinRed, "$.codigo")).isEqualTo("ACCESO_NO_DISPONIBLE");

        red.fijar("192.168.1.50");
        try (ServerSocket ocupado = new ServerSocket(PUERTO, 1, InetAddress.getByName("127.0.0.1"))) {
            HttpResponse<String> puerto = pedir("PUT", "/api/acceso", "{\"activo\":true}");
            assertThat(ocupado.isBound()).isTrue();
            assertThat(puerto.statusCode()).isEqualTo(409);
            assertThat((String) leer(puerto, "$.detail")).contains(String.valueOf(PUERTO));
        }
        assertThat((Boolean) leer(pedir("GET", "/api/acceso", null), "$.activo")).isFalse();
        assertThat(pedir("PUT", "/api/acceso", "{\"activo\":true}").statusCode()).isEqualTo(200);
    }

    @Test
    void elOperadorNoPuedeVerNiCambiarElAcceso() throws Exception {
        crearUsuario(crearSesionAdmin(), "operador1", "OPE");
        iniciar("operador1", definitivaDe("operador1"));
        assertThat(pedir("GET", "/api/acceso", null).statusCode()).isEqualTo(403);
        assertThat(pedir("GET", "/api/acceso/firewall", null).statusCode()).isEqualTo(403);
        assertThat(pedir("PUT", "/api/acceso", "{\"activo\":true}").statusCode()).isEqualTo(403);
    }

    @Test
    void sirveLasPantallasDeAngularSinTaparLaApi() throws Exception {
        HttpResponse<String> pantalla = pedir("GET", "/rifas/5", null);
        assertThat(pantalla.body()).contains("<tq-root>");
        assertThat(pantalla.headers().firstValue("Cache-Control")).hasValue("no-cache");
        assertThat(pantalla.headers().firstValue("Content-Security-Policy")).isPresent();
        assertThat(pedir("GET", "/", null).body()).contains("<tq-root>");
        assertThat(pedir("GET", "/main-ABC123.js", null).headers().firstValue("Cache-Control").orElseThrow())
            .contains("immutable");
        assertThat(pedir("GET", "/no-existe.js", null).statusCode()).isEqualTo(404);
        assertThat(pedir("GET", "/api/no-existe", null).statusCode()).isEqualTo(404);
    }

    // ───────────── apoyo ─────────────

    private org.springframework.mock.web.MockHttpSession crearSesionAdmin() throws Exception {
        return sesionDe(mvc.perform(login("admin", PASSWORD_ADMIN)).andReturn());
    }

    private void iniciar(String usuario, String password) throws Exception {
        cookies = "";
        csrf = "";
        guardarCookies(pedir("GET", "/api/auth/estado", null));
        HttpResponse<String> entrada = pedir("POST", "/api/auth/login",
            "{\"usuario\":\"" + usuario + "\",\"password\":\"" + password + "\"}");
        assertThat(entrada.statusCode()).isEqualTo(200);
        guardarCookies(entrada);
        guardarCookies(pedir("GET", "/api/auth/yo", null));
    }

    private void guardarCookies(HttpResponse<String> respuesta) {
        Map<String, String> todas = new java.util.LinkedHashMap<>();
        for (String par : cookies.split("; ")) {
            if (par.contains("=")) {
                todas.put(par.substring(0, par.indexOf('=')), par.substring(par.indexOf('=') + 1));
            }
        }
        for (String nueva : respuesta.headers().allValues("Set-Cookie")) {
            String par = nueva.split(";")[0];
            todas.put(par.substring(0, par.indexOf('=')), par.substring(par.indexOf('=') + 1));
        }
        todas.values().removeIf(String::isEmpty);
        csrf = todas.getOrDefault("XSRF-TOKEN", "");
        cookies = String.join("; ", todas.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList());
    }

    private HttpResponse<String> pedir(String metodo, String ruta, String cuerpo) throws Exception {
        HttpRequest.Builder peticion = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + local + ruta))
            .method(metodo, cuerpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(cuerpo))
            .header("Content-Type", "application/json");
        if (!cookies.isEmpty()) {
            peticion.header("Cookie", cookies).header("X-XSRF-TOKEN", csrf);
        }
        return pc.send(peticion.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static <T> T leer(HttpResponse<String> respuesta, String ruta) {
        return JsonPath.read(respuesta.body(), ruta);
    }

    /** Sin iniciar sesión, como lo hace un celular nuevo. */
    private X509Certificate descargarAutoridad() throws Exception {
        HttpResponse<byte[]> respuesta = pc.send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + local + "/api/acceso/tiqueo.crt")).build(),
            HttpResponse.BodyHandlers.ofByteArray());
        assertThat(respuesta.headers().firstValue("Content-Type")).hasValue("application/x-x509-ca-cert");
        return (X509Certificate) CertificateFactory.getInstance("X.509")
            .generateCertificate(new ByteArrayInputStream(respuesta.body()));
    }

    /** Petición de un celular que solo confía en {@code autoridad} y entra por {@code nombre}. */
    private static String celular(X509Certificate autoridad, String nombre, String peticion, String... lineas)
            throws Exception {
        KeyStore confianza = KeyStore.getInstance("PKCS12");
        confianza.load(null, null);
        if (autoridad != null) {
            confianza.setCertificateEntry("tiqueo", autoridad);
        }
        TrustManagerFactory fabrica = TrustManagerFactory.getInstance("PKIX");
        SSLContext tls = SSLContext.getInstance("TLS");
        if (autoridad != null) {
            fabrica.init(confianza);
        } else {
            fabrica.init((KeyStore) null);
        }
        tls.init(null, fabrica.getTrustManagers(), null);
        try (Socket base = new Socket("127.0.0.1", PUERTO);
             SSLSocket socket = (SSLSocket) tls.getSocketFactory().createSocket(base, nombre, PUERTO, true)) {
            SSLParameters parametros = socket.getSSLParameters();
            parametros.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(parametros);
            socket.setSoTimeout(10_000);
            String resto = lineas.length == 0 ? "\r\n" : String.join("\r\n", List.of(lineas));
            socket.getOutputStream().write((peticion + " HTTP/1.1\r\nHost: " + nombre + "\r\nConnection: close\r\n"
                + resto).getBytes(StandardCharsets.UTF_8));
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
