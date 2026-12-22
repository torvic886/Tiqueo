package com.tiqueo.auditoria.api;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.auditoria.ConsultaAuditoria.Filtros;
import com.tiqueo.auditoria.ConsultaAuditoria.Pagina;
import com.tiqueo.auditoria.ConsultaAuditoriaService;

/** Consulta de la auditoría (RF-CFG-06). Solo ADM. */
@RestController
@RequestMapping("/api/auditoria")
class AuditoriaController {

    private final ConsultaAuditoriaService auditoria;

    AuditoriaController(ConsultaAuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADM')")
    Pagina buscar(@RequestParam(required = false) String entidad, @RequestParam(required = false) Long usuario,
                  @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate desde,
                  @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate hasta,
                  @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "25") int tamano) {
        return auditoria.buscar(new Filtros(entidad, usuario, desde, hasta), pagina, tamano);
    }
}
