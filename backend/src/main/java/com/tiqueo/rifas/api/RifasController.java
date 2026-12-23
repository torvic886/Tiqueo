package com.tiqueo.rifas.api;

import java.io.IOException;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.tiqueo.rifas.RifasService.DetalleRifa;
import com.tiqueo.rifas.RifasService.Resumen;
import com.tiqueo.rifas.RifasService.ResumenRifa;
import com.tiqueo.rifas.RifasService;
import com.tiqueo.rifas.api.RifasDtos.CambioEstado;
import com.tiqueo.rifas.api.RifasDtos.EdicionPremio;
import com.tiqueo.rifas.api.RifasDtos.EdicionRifa;
import com.tiqueo.rifas.api.RifasDtos.NuevaRifa;
import com.tiqueo.rifas.api.RifasDtos.NuevoPremio;
import com.tiqueo.rifas.api.RifasDtos.OrdenPremios;
import com.tiqueo.rifas.api.RifasDtos.Version;

import jakarta.validation.Valid;

/** Rifas y premios (04_ARQUITECTURA §4). Lectura: todos. Escritura: solo ADM (D-15). */
@RestController
@RequestMapping("/api/rifas")
class RifasController {

    private final RifasService rifas;

    RifasController(RifasService rifas) {
        this.rifas = rifas;
    }

    /** Todas las rifas, o solo las activas con {@code ?activas=true} (selector de la barra superior). */
    @GetMapping
    List<ResumenRifa> listar(@RequestParam(defaultValue = "false") boolean activas) {
        return activas ? rifas.activas() : rifas.listar();
    }

    @GetMapping("/{id}")
    DetalleRifa detalle(@PathVariable Long id) {
        return rifas.detalle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADM')")
    DetalleRifa crear(@Valid @RequestBody NuevaRifa solicitud) {
        return rifas.crear(solicitud.datos());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADM')")
    DetalleRifa actualizar(@PathVariable Long id, @Valid @RequestBody EdicionRifa solicitud) {
        return rifas.actualizar(id, solicitud.datos(), solicitud.version());
    }

    @PostMapping("/{id}/estado")
    @PreAuthorize("hasRole('ADM')")
    DetalleRifa cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambioEstado solicitud) {
        return rifas.cambiarEstado(id, solicitud.estado(), solicitud.motivo(), solicitud.version());
    }

    @PostMapping("/{id}/premios")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADM')")
    DetalleRifa agregarPremio(@PathVariable Long id, @Valid @RequestBody NuevoPremio solicitud) {
        return rifas.agregarPremio(id, solicitud.datos());
    }

    @PutMapping("/{id}/premios/{premioId}")
    @PreAuthorize("hasRole('ADM')")
    DetalleRifa actualizarPremio(@PathVariable Long id, @PathVariable Long premioId,
                                 @Valid @RequestBody EdicionPremio solicitud) {
        return rifas.actualizarPremio(id, premioId, solicitud.datos(), solicitud.version());
    }

    @PostMapping("/{id}/premios/{premioId}/retirar")
    @PreAuthorize("hasRole('ADM')")
    DetalleRifa retirarPremio(@PathVariable Long id, @PathVariable Long premioId,
                              @Valid @RequestBody Version solicitud) {
        return rifas.retirarPremio(id, premioId, solicitud.version());
    }

    @GetMapping("/{id}/resumen")
    Resumen resumen(@PathVariable Long id) {
        return rifas.resumen(id);
    }

    @PutMapping("/{id}/premios/orden")
    @PreAuthorize("hasRole('ADM')")
    DetalleRifa ordenarPremios(@PathVariable Long id, @Valid @RequestBody OrdenPremios solicitud) {
        return rifas.ordenarPremios(id, solicitud.premios());
    }

    @GetMapping("/{id}/premios/{premioId}/imagen")
    ResponseEntity<byte[]> imagen(@PathVariable Long id, @PathVariable Long premioId) {
        return rifas.imagenPremio(id, premioId)
            .map(jpg -> ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
                .body(jpg))
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}/premios/{premioId}/imagen")
    @PreAuthorize("hasRole('ADM')")
    DetalleRifa cambiarImagen(@PathVariable Long id, @PathVariable Long premioId, @RequestParam int version,
                              @RequestParam(required = false) MultipartFile imagen) throws IOException {
        return rifas.cambiarImagenPremio(id, premioId, imagen == null ? new byte[0] : imagen.getBytes(), version);
    }

    @DeleteMapping("/{id}/premios/{premioId}/imagen")
    @PreAuthorize("hasRole('ADM')")
    DetalleRifa quitarImagen(@PathVariable Long id, @PathVariable Long premioId, @RequestParam int version) {
        return rifas.cambiarImagenPremio(id, premioId, null, version);
    }
}
