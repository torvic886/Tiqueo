package com.tiqueo.seguridad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

/** Reglas de bloqueo del usuario (D-33), sin base de datos. */
class UsuarioTest {

    private static final Instant T0 = Instant.parse("2026-12-19T15:00:00Z");
    private static final Duration CINCO_MIN = Duration.ofMinutes(5);

    @Test
    void normalizaElNombreDeUsuario() {
        assertThat(Usuario.normalizar("  Sandra.Ope ")).isEqualTo("sandra.ope");
        assertThat(new Usuario(" ADMIN ", " Ana ", "hash", Rol.ADM, T0).getUsuario()).isEqualTo("admin");
    }

    @Test
    void seBloqueaAlQuintoFalloYReiniciaLaCuenta() {
        Usuario usuario = new Usuario("ana", "Ana", "hash", Rol.OPE, T0);
        for (int i = 1; i <= 4; i++) {
            assertThat(usuario.registrarIntentoFallido(T0, 5, CINCO_MIN)).isFalse();
        }
        assertThat(usuario.intentosRestantes(5)).isEqualTo(1);
        assertThat(usuario.registrarIntentoFallido(T0, 5, CINCO_MIN)).isTrue();
        assertThat(usuario.estaBloqueado(T0)).isTrue();
        assertThat(usuario.minutosDeBloqueoRestantes(T0.plusSeconds(61))).isEqualTo(4);
        assertThat(usuario.estaBloqueado(T0.plus(CINCO_MIN))).isFalse();
        assertThat(usuario.intentosRestantes(5)).isEqualTo(5);
    }

    @Test
    void unIngresoCorrectoBorraLosFallos() {
        Usuario usuario = new Usuario("ana", "Ana", "hash", Rol.OPE, T0);
        usuario.registrarIntentoFallido(T0, 5, CINCO_MIN);
        usuario.registrarIngresoCorrecto(T0);
        assertThat(usuario.intentosRestantes(5)).isEqualTo(5);
    }
}
