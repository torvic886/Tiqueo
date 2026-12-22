package com.tiqueo.configuracion.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.configuracion.ConsultaRespaldos.Copia;
import com.tiqueo.configuracion.ConsultaRespaldos.Estado;
import com.tiqueo.configuracion.ConsultaRespaldos.Falla;
import com.tiqueo.configuracion.ConsultaRespaldos.Respaldo;
import com.tiqueo.configuracion.ConsultaRespaldos.Restauracion;
import com.tiqueo.configuracion.RespaldosService;
import com.tiqueo.configuracion.infra.UnidadesExtraibles.Unidad;

/** Respaldos: solo ADM (D-15). */
@RestController
@RequestMapping("/api/respaldos")
@PreAuthorize("hasRole('ADM')")
class RespaldosController {

    private final RespaldosService respaldos;

    RespaldosController(RespaldosService respaldos) {
        this.respaldos = respaldos;
    }

    record Programacion(String carpeta, String hora) {
    }

    record DestinoUsb(String unidad) {
    }

    record Confirmacion(String confirmacion) {
    }

    /** {@code falla} es {@code null} si todo está bien. */
    record Aviso(Falla falla) {
    }

    @GetMapping
    Estado estado() {
        return respaldos.estado();
    }

    @GetMapping("/aviso")
    Aviso aviso() {
        return new Aviso(respaldos.falla().orElse(null));
    }

    @PutMapping("/programacion")
    Estado configurar(@RequestBody Programacion cuerpo) {
        return respaldos.configurar(cuerpo.carpeta(), cuerpo.hora());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Respaldo respaldar() {
        return respaldos.respaldarAhora();
    }

    @GetMapping("/unidades")
    List<Unidad> unidades() {
        return respaldos.unidades();
    }

    @PostMapping("/{archivo}/copiar-usb")
    Copia copiar(@PathVariable String archivo, @RequestBody DestinoUsb cuerpo) {
        return respaldos.copiarAUsb(archivo, cuerpo.unidad());
    }

    @PostMapping("/{archivo}/restaurar")
    Restauracion restaurar(@PathVariable String archivo, @RequestBody Confirmacion cuerpo) {
        return respaldos.restaurar(archivo, cuerpo.confirmacion());
    }
}
