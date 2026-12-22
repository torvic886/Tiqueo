package com.tiqueo.importacion.dominio;

import java.util.List;

import com.tiqueo.clientes.ClienteExistente;
import com.tiqueo.clientes.dominio.DatosCliente;

/** Fila clasificada. {@code existente} y {@code cambios} solo tienen valor si el cliente ya está registrado. */
public record FilaRevisada(FilaExcel original, EstadoFila estado, DatosCliente datos, boolean autoriza,
                           String motivo, ClienteExistente existente, List<Cambio> cambios) {

    /** Un dato distinto: lo que hay en Tiqueo y lo que trae el archivo. */
    public record Cambio(String campo, String etiqueta, String actual, String nuevo) {
    }
}
