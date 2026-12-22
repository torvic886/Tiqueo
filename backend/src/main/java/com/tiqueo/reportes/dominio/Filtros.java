package com.tiqueo.reportes.dominio;

import java.time.LocalDate;

/** Filtros comunes; {@code null} significa "todos". {@code usuarioId} es quien entregó las boletas. */
public record Filtros(Long rifaId, Long premioId, Long usuarioId, String cedula, LocalDate desde, LocalDate hasta) {
}
