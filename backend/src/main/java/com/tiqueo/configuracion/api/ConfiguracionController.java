package com.tiqueo.configuracion.api;

import java.io.IOException;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.tiqueo.configuracion.Ajustes;
import com.tiqueo.configuracion.ConfiguracionService;
import com.tiqueo.configuracion.ConfiguracionService.Cambios;

/** Ajustes generales y de la boleta. Solo ADM, salvo lo que Generar necesita. */
@RestController
@RequestMapping("/api/configuracion")
class ConfiguracionController {

    private final ConfiguracionService configuracion;

    ConfiguracionController(ConfiguracionService configuracion) {
        this.configuracion = configuracion;
    }

    /** Lo que la pantalla Generar necesita saber, también para el operador. */
    record Operacion(int confirmarCantidadMayorA) {
    }

    @GetMapping("/operacion")
    Operacion operacion() {
        return new Operacion(configuracion.ajustes().confirmarCantidadMayorA());
    }

    @GetMapping
    @PreAuthorize("hasRole('ADM')")
    Ajustes ajustes() {
        return configuracion.ajustes();
    }

    @PutMapping
    @PreAuthorize("hasRole('ADM')")
    Ajustes guardar(@RequestBody Cambios cambios) {
        return configuracion.guardar(cambios);
    }

    @GetMapping("/logo")
    @PreAuthorize("hasRole('ADM')")
    ResponseEntity<byte[]> logo() {
        return configuracion.logo()
            .map(png -> ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.noStore())
                .body(png))
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/logo")
    @PreAuthorize("hasRole('ADM')")
    Ajustes cambiarLogo(@RequestParam(required = false) MultipartFile logo) throws IOException {
        return configuracion.cambiarLogo(logo == null ? null : logo.getBytes());
    }

    @DeleteMapping("/logo")
    @PreAuthorize("hasRole('ADM')")
    Ajustes quitarLogo() {
        return configuracion.quitarLogo();
    }
}
