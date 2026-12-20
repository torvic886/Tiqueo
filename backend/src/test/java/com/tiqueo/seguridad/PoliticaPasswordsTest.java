package com.tiqueo.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PoliticaPasswordsTest {

    private final PoliticaPasswords politica = new PoliticaPasswords();

    @Test
    void detectaContrasenasComunesConNumerosOSustituciones() {
        assertThat(politica.esComun("password")).isTrue();
        assertThat(politica.esComun("colombia2026")).isTrue();
        assertThat(politica.esComun("p@ssw0rd123")).isTrue();
        assertThat(politica.esComun("2026millonarios!")).isTrue();
        assertThat(politica.esComun("87654321")).isTrue();
        assertThat(politica.esComun("abcdefgh")).isTrue();
        assertThat(politica.esComun("12121212")).isTrue();
    }

    @Test
    void aceptaContrasenasPocoComunes() {
        assertThat(politica.esComun("girasol-verde-73")).isFalse();
        assertThat(politica.esComun("hdcw-7747")).isFalse();
        assertThat(politica.esComun("clave-segura-1")).isFalse();
    }
}
