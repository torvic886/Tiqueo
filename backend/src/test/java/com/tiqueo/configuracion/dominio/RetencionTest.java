package com.tiqueo.configuracion.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** D-31: 7 diarios y 4 semanales. */
class RetencionTest {

    private static final LocalDateTime LUNES = LocalDateTime.of(2026, 12, 21, 8, 0);

    @Test
    void conservaSieteDiasYElUltimoDeCuatroSemanas() {
        List<ArchivoRespaldo> respaldos = new ArrayList<>();
        for (int dia = 0; dia < 40; dia++) {
            respaldos.add(ArchivoRespaldo.nuevo(LUNES.minusDays(dia), 1, false));
        }
        List<ArchivoRespaldo> quedan = new ArrayList<>(respaldos);
        quedan.removeAll(Retencion.sobrantes(respaldos));

        // Del 15 al 21 (diarios), y los domingos 13 y 6 (la semana del 14 al 20 y la del 21 ya están en los diarios).
        assertThat(quedan).extracting(r -> r.fecha().getDayOfMonth()).containsExactly(21, 20, 19, 18, 17, 16, 15, 13, 6);
    }

    @Test
    void conservaTodosLosDeUnMismoDiaYNoBorraTrasUnaPausaLarga() {
        List<ArchivoRespaldo> respaldos = List.of(ArchivoRespaldo.nuevo(LUNES, 1, false),
            ArchivoRespaldo.nuevo(LUNES, 2, false), ArchivoRespaldo.nuevo(LUNES, 1, true),
            ArchivoRespaldo.nuevo(LUNES.minusMonths(5), 1, false));
        assertThat(Retencion.sobrantes(respaldos)).isEmpty();
    }

    @Test
    void soloReconoceArchivosDeTiqueo() {
        assertThat(ArchivoRespaldo.de("tiqueo_20261221_0800.dump")).isPresent();
        assertThat(ArchivoRespaldo.de("tiqueo_20261221_0800_2_previo.dump")).get()
            .matches(ArchivoRespaldo::previo).extracting(ArchivoRespaldo::fecha).isEqualTo(LUNES);
        for (String ajeno : List.of("fotos.zip", "../tiqueo_20261221_0800.dump", "tiqueo_20261221_0800.dump.parcial",
            "tiqueo_20261399_0800.dump", "tiqueo_20261221_0800.dump\n", "")) {
            assertThat(ArchivoRespaldo.de(ajeno)).as(ajeno).isEmpty();
        }
        assertThat(ArchivoRespaldo.de(null)).isEmpty();
    }
}
