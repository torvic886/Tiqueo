package com.tiqueo.agente;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** API de Tiqueo para el agente (04_ARQUITECTURA §4). */
final class ClienteTiqueo implements Tiqueo {

    private static final Duration ESPERA = Duration.ofSeconds(10);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final JsonMapper json = JsonMapper.builder().build();
    private final String base;
    private final Path token;

    ClienteTiqueo(String url, Path token) {
        this.base = url.replaceAll("/+$", "") + "/api/agente";
        this.token = token;
    }

    @Override
    public String latido(Latido latido) throws IOException, InterruptedException {
        return json.readTree(enviar("/latido", latido)).path("impresora").asString("");
    }

    @Override
    public Optional<Trabajo> tomar() throws IOException, InterruptedException {
        List<Trabajo> trabajos = json.readValue(enviar("/trabajos/tomar", Map.of()), new TypeReference<>() { });
        return trabajos.stream().findFirst();
    }

    @Override
    public void resultado(long trabajoId, String error) throws IOException, InterruptedException {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("impreso", error == null);
        cuerpo.put("error", error);
        enviar("/trabajos/" + trabajoId + "/resultado", cuerpo);
    }

    @Override
    public Optional<byte[]> logo() throws IOException, InterruptedException {
        HttpResponse<byte[]> respuesta = http.send(peticion("/logo").GET().build(), BodyHandlers.ofByteArray());
        if (respuesta.statusCode() == 404) {
            return Optional.empty();
        }
        revisar(respuesta);
        return Optional.of(respuesta.body());
    }

    private byte[] enviar(String ruta, Object cuerpo) throws IOException, InterruptedException {
        HttpResponse<byte[]> respuesta = http.send(peticion(ruta).header("Content-Type", "application/json")
            .POST(BodyPublishers.ofByteArray(json.writeValueAsBytes(cuerpo))).build(), BodyHandlers.ofByteArray());
        revisar(respuesta);
        return respuesta.body();
    }

    /** El token se lee cada vez: si el administrador lo cambia, no hay que reiniciar el agente. */
    private HttpRequest.Builder peticion(String ruta) throws IOException {
        return HttpRequest.newBuilder(URI.create(base + ruta)).timeout(ESPERA)
            .header("Authorization", "Bearer " + Files.readString(token).strip());
    }

    private static void revisar(HttpResponse<?> respuesta) throws IOException {
        if (respuesta.statusCode() / 100 != 2) {
            throw new IOException("Tiqueo respondió " + respuesta.statusCode() + " a " + respuesta.uri().getPath());
        }
    }
}
