package com.tiqueo.importacion.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NombreCompletoTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Ana Gómez | Ana | Gómez",
        "Juan Pérez Rojas | Juan | Pérez Rojas",
        "ANA MARÍA GÓMEZ | ANA MARÍA | GÓMEZ",
        "Juan Carlos Pérez Rojas | Juan Carlos | Pérez Rojas",
        "Ana María Isabel Ruiz Peña | Ana María Isabel | Ruiz Peña",
        "Pedro de la Cruz | Pedro | de la Cruz",
        "Pedro De La Cruz Ruiz | Pedro | De La Cruz Ruiz",
        "María del Carmen Ruiz | María del Carmen | Ruiz",
        "Juan de Dios Pérez Gómez | Juan de Dios | Pérez Gómez",
        "'  Óscar   Iván  Niño ' | Óscar Iván | Niño",
        "Cher | Cher | ''",
        "'' | '' | ''",
        "Ana de | Ana | de",
    })
    void separa(String texto, String nombres, String apellidos) {
        assertThat(NombreCompleto.separar(texto)).isEqualTo(new NombreCompleto(nombres, apellidos));
    }

    @Test
    void reconoceSiElNombreVieneEnUnaColumnaOEnDos() {
        assertThat(Encabezado.proponer(List.of("Nombre", "Cedula", "CEL"), Map.of()))
            .isEqualTo(Map.of(Campo.NOMBRE_COMPLETO, 0, Campo.CEDULA, 1, Campo.TELEFONO, 2));
        assertThat(Encabezado.proponer(List.of("Nombres y apellidos", "CC", "Tel"), Map.of()))
            .isEqualTo(Map.of(Campo.NOMBRE_COMPLETO, 0, Campo.CEDULA, 1, Campo.TELEFONO, 2));
        // Lo que se recuerda de un archivo de una columna no estorba en uno de dos.
        Map<Campo, Integer> dos = Map.of(Campo.NOMBRES, 0, Campo.APELLIDOS, 1, Campo.CEDULA, 2, Campo.TELEFONO, 3);
        List<String> titulos = List.of("Nombre", "Apellido", "Cédula", "Cel");
        assertThat(Encabezado.proponer(titulos, Map.of())).isEqualTo(dos);
        assertThat(Encabezado.proponer(titulos, Map.of("nombreCompleto", "Nombre"))).isEqualTo(dos);
        assertThat(Encabezado.proponer(List.of("Nombre", "Cédula", "Cel"), Map.of("nombres", "Nombre")))
            .containsEntry(Campo.NOMBRE_COMPLETO, 0).doesNotContainKey(Campo.NOMBRES);
    }
}
