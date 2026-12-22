package com.tiqueo.impresion.api;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.impresion.ColaImpresion.AjustesImpresora;
import com.tiqueo.impresion.ColaImpresion.EstadoImpresora;
import com.tiqueo.impresion.ColaImpresion.FilaTrabajo;
import com.tiqueo.impresion.ColaImpresion.FiltrosCola;
import com.tiqueo.impresion.ColaImpresion.PaginaTrabajos;
import com.tiqueo.impresion.ColaService;
import com.tiqueo.impresion.ImpresionService.EstadoImpresion;

/** Estado de la impresora y cola (04_ARQUITECTURA §4). El OPE solo ve y reintenta lo que él entregó. */
@RestController
@RequestMapping("/api/impresion")
class ImpresionController {

    private final ColaService cola;

    ImpresionController(ColaService cola) {
        this.cola = cola;
    }

    record Eleccion(String impresora) {
    }

    record Vaciada(int canceladas) {
    }

    @GetMapping("/estado")
    EstadoImpresora estado() {
        return cola.estado();
    }

    @GetMapping("/trabajos")
    PaginaTrabajos trabajos(@RequestParam(required = false) Long rifa,
                            @RequestParam(required = false) EstadoImpresion estado,
                            @RequestParam(required = false) String tipo, @RequestParam(required = false) String q,
                            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate desde,
                            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate hasta,
                            @RequestParam(defaultValue = "0") int pagina,
                            @RequestParam(defaultValue = "20") int tamano) {
        return cola.buscar(new FiltrosCola(rifa, estado, tipo, q, desde, hasta), pagina, tamano);
    }

    @GetMapping("/trabajos/{id}")
    FilaTrabajo trabajo(@PathVariable long id) {
        return cola.trabajo(id);
    }

    @PostMapping("/trabajos/{id}/reintentar")
    FilaTrabajo reintentar(@PathVariable long id) {
        return cola.reintentar(id);
    }

    @PostMapping("/trabajos/{id}/confirmar")
    FilaTrabajo confirmar(@PathVariable long id) {
        return cola.darPorImpresa(id);
    }

    @PostMapping("/trabajos/vaciar")
    @PreAuthorize("hasRole('ADM')")
    Vaciada vaciar() {
        return new Vaciada(cola.vaciar());
    }

    @PostMapping("/prueba")
    @PreAuthorize("hasRole('ADM')")
    @ResponseStatus(HttpStatus.CREATED)
    FilaTrabajo prueba() {
        return cola.prueba();
    }

    @GetMapping("/ajustes")
    @PreAuthorize("hasRole('ADM')")
    AjustesImpresora ajustes() {
        return cola.ajustes();
    }

    @PutMapping("/ajustes")
    @PreAuthorize("hasRole('ADM')")
    AjustesImpresora elegir(@RequestBody Eleccion eleccion) {
        return cola.elegirImpresora(eleccion.impresora());
    }

    @PostMapping("/token")
    @PreAuthorize("hasRole('ADM')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void renovarToken() {
        cola.renovarToken();
    }
}
