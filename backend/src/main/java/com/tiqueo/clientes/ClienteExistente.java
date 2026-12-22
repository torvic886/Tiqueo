package com.tiqueo.clientes;

import com.tiqueo.clientes.dominio.DatosCliente;

/** Lo que la importación necesita saber de un cliente ya registrado para compararlo con el archivo. */
public record ClienteExistente(long id, DatosCliente datos, boolean autorizaDatos, int version) {
}
