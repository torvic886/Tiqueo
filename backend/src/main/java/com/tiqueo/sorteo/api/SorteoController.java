package com.tiqueo.sorteo.api;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.sorteo.ConsultaSorteo.EstadoSorteo;
import com.tiqueo.sorteo.ConsultaSorteo.Revision;
import com.tiqueo.sorteo.SorteoService;
import com.tiqueo.sorteo.VerificacionService;

/** Sorteo y ganadores: solo ADM (D-15). Verificar una boleta: todos (RF-GAN-08). */
@RestController
class SorteoController {

    private final SorteoService sorteo;
    private final VerificacionService verificacion;

    SorteoController(SorteoService sorteo, VerificacionService verificacion) {
        this.sorteo = sorteo;
        this.verificacion = verificacion;
    }

    /** {@code lectura}: texto completo del QR o, si no se puede leer, el número digitado. */
    record Lectura(long premioId, String lectura) {
    }

    record Codigo(String qr) {
    }

    @GetMapping("/api/rifas/{id}/sorteo")
    @PreAuthorize("hasRole('ADM')")
    EstadoSorteo estado(@PathVariable long id) {
        return sorteo.estado(id);
    }

    @PostMapping("/api/rifas/{id}/sorteo/validar")
    @PreAuthorize("hasRole('ADM')")
    Revision validar(@PathVariable long id, @RequestBody Lectura cuerpo) {
        return sorteo.validar(id, cuerpo.premioId(), cuerpo.lectura());
    }

    @PostMapping("/api/rifas/{id}/sorteo/ganadores")
    @PreAuthorize("hasRole('ADM')")
    EstadoSorteo registrarGanador(@PathVariable long id, @RequestBody Lectura cuerpo) {
        return sorteo.registrarGanador(id, cuerpo.premioId(), cuerpo.lectura());
    }

    @GetMapping("/api/rifas/{id}/acta.pdf")
    @PreAuthorize("hasRole('ADM')")
    ResponseEntity<byte[]> acta(@PathVariable long id) {
        byte[] pdf = sorteo.acta(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("acta-sorteo-" + id + ".pdf").build().toString())
            .body(pdf);
    }

    @PostMapping("/api/boletas/verificar")
    Revision verificar(@RequestBody Codigo cuerpo) {
        return verificacion.verificar(cuerpo.qr());
    }
}
