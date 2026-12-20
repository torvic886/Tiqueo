package com.tiqueo.clientes.api;

import com.tiqueo.clientes.dominio.DatosCliente;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Contratos JSON de {@code /api/clientes}. Las reglas de formato (cédula, teléfono) las aplica
 * {@link DatosCliente} después de normalizar, para aceptar "1.098.765.432" o "300 123 4567".
 */
public final class ClientesDtos {

    private ClientesDtos() {
    }

    public record NuevoCliente(
        @Size(max = 30) String cedula,
        @Size(max = 200) String nombres,
        @Size(max = 200) String apellidos,
        @Size(max = 30) String telefono,
        boolean autorizaDatos) {

        DatosCliente datos() {
            return new DatosCliente(cedula, nombres, apellidos, telefono);
        }
    }

    public record EdicionCliente(
        @Size(max = 30) String cedula,
        @Size(max = 200) String nombres,
        @Size(max = 200) String apellidos,
        @Size(max = 30) String telefono,
        @NotNull Integer version) {

        DatosCliente datos() {
            return new DatosCliente(cedula, nombres, apellidos, telefono);
        }
    }
}
