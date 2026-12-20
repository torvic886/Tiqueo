package com.tiqueo.clientes.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Normalización y validación de los datos del cliente (RN-CLI-01 y RN-CLI-02). */
class DatosClienteTest {

    @Test
    void quitaSeparadoresYEspaciosSobrantes() {
        DatosCliente datos = DatosCliente.normalizar(" 1.098.765-432 ", " Juan   Carlos ", "Pérez", "(300) 123-45.67");
        assertThat(datos).isEqualTo(new DatosCliente("1098765432", "Juan Carlos", "Pérez", "3001234567"));
        assertThat(datos.errores()).isEmpty();
    }

    @Test
    void validaLongitudesDeCedulaYTelefono() {
        assertThat(DatosCliente.normalizar("123", "A", "B", "123456").errores()).containsOnlyKeys("cedula", "telefono");
        assertThat(DatosCliente.normalizar("1234", "A", "B", "1234567").errores()).isEmpty();
        assertThat(DatosCliente.normalizar("12345678901", "A", "B", "12345678901").errores())
            .containsOnlyKeys("cedula", "telefono");
        assertThat(DatosCliente.normalizar("12E4567", "A", "B", "3001234567").errores()).containsOnlyKeys("cedula");
    }

    @Test
    void nombresYApellidosSonObligatoriosConMaximo80() {
        assertThat(DatosCliente.normalizar("1234567", "  ", null, "3001234567").errores())
            .containsOnlyKeys("nombres", "apellidos");
        assertThat(DatosCliente.normalizar("1234567", "x".repeat(81), "B", "3001234567").errores())
            .containsOnlyKeys("nombres");
    }
}
