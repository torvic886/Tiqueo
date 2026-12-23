package com.tiqueo.entregas.api;

import java.util.List;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.entregas.BoletasService;
import com.tiqueo.entregas.ConsultaBoletas.BoletasRifa;
import com.tiqueo.entregas.ConsultaBoletas.DetalleBoleta;
import com.tiqueo.entregas.ConsultaBoletas.Filtros;
import com.tiqueo.entregas.ConsultaBoletas.FiltroEstado;
import com.tiqueo.entregas.ConsultaBoletas.PaginaBoletas;
import com.tiqueo.entregas.ConsultaBoletas.PaginaEntregas;

/** Historial (RF-HIS). El OPE solo ve lo que él entregó; anular es exclusivo del ADM (RN-ANU-01). */
@RestController
class BoletasController {

    private final BoletasService boletas;

    BoletasController(BoletasService boletas) {
        this.boletas = boletas;
    }

    record Motivo(String motivo) {
    }

    record Reimpresion(String motivo, boolean retirada) {
    }

    @GetMapping("/api/boletas")
    PaginaBoletas buscar(@RequestParam(required = false) Long rifa, @RequestParam(required = false) Long premio,
                         @RequestParam(required = false) Long cliente, @RequestParam(required = false) Long usuario,
                         @RequestParam(required = false) String q,
                         @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate desde,
                         @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate hasta,
                         @RequestParam(defaultValue = "TODAS") FiltroEstado estado,
                         @RequestParam(defaultValue = "0") int pagina,
                         @RequestParam(defaultValue = "20") int tamano) {
        return boletas.boletas(new Filtros(rifa, premio, cliente, usuario, q, desde, hasta), estado, pagina, tamano);
    }

    @GetMapping("/api/boletas/por-rifa")
    List<BoletasRifa> porRifa(@RequestParam long cliente) {
        return boletas.porRifa(cliente);
    }

    @GetMapping("/api/entregas/historial")
    PaginaEntregas entregas(@RequestParam(required = false) Long rifa, @RequestParam(required = false) Long premio,
                            @RequestParam(required = false) Long cliente, @RequestParam(required = false) Long usuario,
                            @RequestParam(required = false) String q,
                            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate desde,
                            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate hasta,
                            @RequestParam(defaultValue = "0") int pagina,
                            @RequestParam(defaultValue = "20") int tamano) {
        return boletas.entregas(new Filtros(rifa, premio, cliente, usuario, q, desde, hasta), pagina, tamano);
    }

    @GetMapping("/api/boletas/{id}")
    DetalleBoleta detalle(@PathVariable long id) {
        return boletas.detalle(id);
    }

    @PostMapping("/api/boletas/{id}/reimprimir")
    DetalleBoleta reimprimir(@PathVariable long id, @RequestBody Reimpresion cuerpo) {
        return boletas.reimprimir(id, cuerpo.motivo(), cuerpo.retirada());
    }

    @PostMapping("/api/boletas/{id}/anular")
    @PreAuthorize("hasRole('ADM')")
    DetalleBoleta anular(@PathVariable long id, @RequestBody Motivo cuerpo) {
        return boletas.anular(id, cuerpo.motivo());
    }
}
