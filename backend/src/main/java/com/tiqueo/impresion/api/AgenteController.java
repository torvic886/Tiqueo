package com.tiqueo.impresion.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.configuracion.ConfiguracionService;
import com.tiqueo.impresion.AgenteService;
import com.tiqueo.impresion.AgenteService.Instrucciones;
import com.tiqueo.impresion.AgenteService.Latido;
import com.tiqueo.impresion.dominio.TrabajoAgente;

/** API del agente de impresión. Solo con el token de la estación (ver {@code SeguridadAgenteConfig}). */
@RestController
@RequestMapping("/api/agente")
class AgenteController {

    private final AgenteService agente;
    private final ConfiguracionService configuracion;

    AgenteController(AgenteService agente, ConfiguracionService configuracion) {
        this.agente = agente;
        this.configuracion = configuracion;
    }

    record Resultado(boolean impreso, String error) {
    }

    @PostMapping("/latido")
    Instrucciones latido(@RequestBody Latido latido) {
        return agente.latido(latido);
    }

    @PostMapping("/trabajos/tomar")
    List<TrabajoAgente> tomar(@AuthenticationPrincipal Long estacion, @RequestParam(defaultValue = "1") int maximo) {
        return agente.tomar(estacion, maximo);
    }

    @PostMapping("/trabajos/{id}/resultado")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resultado(@AuthenticationPrincipal Long estacion, @PathVariable long id, @RequestBody Resultado resultado) {
        agente.resultado(estacion, id, resultado.impreso(), resultado.error());
    }

    @GetMapping("/logo")
    ResponseEntity<byte[]> logo() {
        return configuracion.logo().map(png -> ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(png))
            .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
