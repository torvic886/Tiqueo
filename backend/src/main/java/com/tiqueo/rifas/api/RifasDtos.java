package com.tiqueo.rifas.api;

import java.time.LocalDate;
import java.util.List;

import com.tiqueo.rifas.dominio.DatosPremio;
import com.tiqueo.rifas.dominio.DatosRifa;
import com.tiqueo.rifas.dominio.EstadoRifa;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Solicitudes de la API de rifas. Las reglas de cada campo están en {@link DatosRifa} y {@link DatosPremio}. */
final class RifasDtos {

    private RifasDtos() {
    }

    record NuevaRifa(@Size(max = 400) String nombre, @Size(max = 4000) String descripcion, LocalDate fechaSorteo,
                     @Size(max = 400) String autorizacion) {

        DatosRifa datos() {
            return new DatosRifa(nombre, descripcion, fechaSorteo, autorizacion);
        }
    }

    record EdicionRifa(@Size(max = 400) String nombre, @Size(max = 4000) String descripcion, LocalDate fechaSorteo,
                       @Size(max = 400) String autorizacion, @NotNull Integer version) {

        DatosRifa datos() {
            return new DatosRifa(nombre, descripcion, fechaSorteo, autorizacion);
        }
    }

    record CambioEstado(@NotNull EstadoRifa estado, @Size(max = 1000) String motivo, @NotNull Integer version) {
    }

    record NuevoPremio(@Size(max = 400) String nombre, @Size(max = 2000) String descripcion) {

        DatosPremio datos() {
            return new DatosPremio(nombre, descripcion);
        }
    }

    record EdicionPremio(@Size(max = 400) String nombre, @Size(max = 2000) String descripcion,
                         @NotNull Integer version) {

        DatosPremio datos() {
            return new DatosPremio(nombre, descripcion);
        }
    }

    record OrdenPremios(@NotNull @Size(max = 1000) List<@NotNull Long> premios) {
    }

    record Version(@NotNull Integer version) {
    }
}
