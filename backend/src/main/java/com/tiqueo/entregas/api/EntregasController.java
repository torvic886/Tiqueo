package com.tiqueo.entregas.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.entregas.EntregasService;
import com.tiqueo.entregas.EntregasService.Conteo;
import com.tiqueo.entregas.EntregasService.DetalleEntrega;
import com.tiqueo.entregas.EntregasService.ResumenEntrega;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Entregas de boletas (04_ARQUITECTURA §4). OPE y ADM; el OPE solo ve sus propias entregas. */
@RestController
@RequestMapping("/api/entregas")
class EntregasController {

    private final EntregasService entregas;

    EntregasController(EntregasService entregas) {
        this.entregas = entregas;
    }

    record NuevaEntrega(@NotNull Long rifaId, @NotNull Long premioId, @NotNull Long clienteId,
                        @NotNull Integer cantidad) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    DetalleEntrega entregar(@Valid @RequestBody NuevaEntrega solicitud) {
        return entregas.entregar(solicitud.rifaId(), solicitud.premioId(), solicitud.clienteId(), solicitud.cantidad());
    }

    /** Entregas de hoy en la rifa, las más recientes primero (RF-GEN-10). */
    @GetMapping
    List<ResumenEntrega> deHoy(@RequestParam long rifa, @RequestParam(defaultValue = "10") int limite) {
        return entregas.deHoy(rifa, limite);
    }

    @GetMapping("/{id}")
    DetalleEntrega detalle(@PathVariable long id) {
        return entregas.detalle(id);
    }

    /** Boletas del cliente en la rifa y en total (D-22). */
    @GetMapping("/conteo")
    Conteo conteo(@RequestParam long cliente, @RequestParam long rifa) {
        return entregas.conteo(cliente, rifa);
    }
}
