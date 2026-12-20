package com.tiqueo.clientes.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

import com.tiqueo.clientes.ClientesService;
import com.tiqueo.clientes.ConsultaClientes.Ficha;
import com.tiqueo.clientes.ConsultaClientes.Filtro;
import com.tiqueo.clientes.ConsultaClientes.Orden;
import com.tiqueo.clientes.ConsultaClientes.Pagina;
import com.tiqueo.clientes.api.ClientesDtos.EdicionCliente;
import com.tiqueo.clientes.api.ClientesDtos.NuevoCliente;
import com.tiqueo.compartido.error.ErrorNegocio;

import jakarta.validation.Valid;

/**
 * Clientes (04_ARQUITECTURA §4). OPE: buscar, registrar, activar y registrar la autorización de datos.
 * ADM: además editar y desactivar (D-15, RF-CLI-03).
 */
@RestController
@RequestMapping("/api/clientes")
class ClientesController {

    private final ClientesService clientes;

    ClientesController(ClientesService clientes) {
        this.clientes = clientes;
    }

    @GetMapping
    Pagina buscar(@RequestParam(defaultValue = "") String q,
                  @RequestParam(defaultValue = "TODOS") Filtro filtro,
                  @RequestParam(defaultValue = "NOMBRE") Orden orden,
                  @RequestParam(defaultValue = "0") int pagina,
                  @RequestParam(defaultValue = "20") int tamano) {
        return clientes.buscar(q, filtro, orden, pagina, tamano);
    }

    /** Búsqueda exacta para Generar. 404 con {@code CLIENTE_NO_ENCONTRADO} si no existe (RF-GEN-03). */
    @GetMapping("/cedula/{cedula}")
    ResponseEntity<Ficha> porCedula(@PathVariable String cedula) {
        return clientes.buscarPorCedula(cedula)
            .map(ResponseEntity::ok)
            .orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND,
                "CLIENTE_NO_ENCONTRADO", "No hay un cliente con esa cédula."));
    }

    @GetMapping("/{id}")
    Ficha ficha(@PathVariable Long id) {
        return clientes.ficha(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Ficha registrar(@Valid @RequestBody NuevoCliente solicitud) {
        return clientes.registrar(solicitud.datos(), solicitud.autorizaDatos());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADM')")
    Ficha actualizar(@PathVariable Long id, @Valid @RequestBody EdicionCliente solicitud) {
        return clientes.actualizar(id, solicitud.datos(), solicitud.version());
    }

    @PostMapping("/{id}/activar")
    Ficha activar(@PathVariable Long id) {
        return clientes.cambiarActivo(id, true);
    }

    @PostMapping("/{id}/desactivar")
    @PreAuthorize("hasRole('ADM')")
    Ficha desactivar(@PathVariable Long id) {
        return clientes.cambiarActivo(id, false);
    }

    @PostMapping("/{id}/autorizacion-datos")
    Ficha autorizarDatos(@PathVariable Long id) {
        return clientes.autorizarDatos(id);
    }
}
