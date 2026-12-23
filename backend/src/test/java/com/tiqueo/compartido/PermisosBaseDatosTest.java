package com.tiqueo.compartido;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.tiqueo.soporte.PruebaIntegracion;

/**
 * La aplicación se conecta como {@code tiqueo_app}: puede insertar auditoría pero no modificarla ni borrarla,
 * y no puede borrar datos de negocio (C-19, RNF-15). Además, Flyway migró y Hibernate validó el esquema
 * (C-20): si no, el contexto no arrancaría.
 */
class PermisosBaseDatosTest extends PruebaIntegracion {

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JdbcTemplate plantilla;

    @Autowired
    private AuditoriaService auditoria;

    @Test
    void laAplicacionUsaElUsuarioLimitado() {
        assertThat(jdbc.sql("SELECT current_user").query(String.class).single()).isEqualTo("tiqueo_app");
    }

    @Test
    void laAuditoriaSoloAdmiteInsertar() {
        auditoria.registrarComo(null, "PRUEBA", "SISTEMA", null, Map.of("nota", "sintética"));
        assertThat(jdbc.sql("SELECT count(*) FROM auditoria").query(Long.class).single()).isEqualTo(1L);
        assertThat(jdbc.sql("SELECT detalle->>'nota' FROM auditoria").query(String.class).single())
            .isEqualTo("sintética");

        assertThatThrownBy(() -> jdbc.sql("UPDATE auditoria SET accion = 'ALTERADA'").update())
            .isInstanceOf(DataAccessException.class).hasMessageContaining("permission denied");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM auditoria").update())
            .isInstanceOf(DataAccessException.class).hasMessageContaining("permission denied");
    }

    @Test
    void noSePuedenBorrarUsuariosNiConfiguracion() {
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM usuarios").update())
            .isInstanceOf(DataAccessException.class).hasMessageContaining("permission denied");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM configuracion").update())
            .isInstanceOf(DataAccessException.class).hasMessageContaining("permission denied");
    }

    @Test
    void laConfiguracionInicialTraeLosValoresPorDefecto() {
        assertThat(jdbc.sql("SELECT valor_texto FROM configuracion WHERE clave = 'nombre_visible'")
            .query(String.class).single()).isEqualTo("Tiqueo");
    }

    /** RNF-16: el mensaje de un error de la base va al registro; no debe llevar la cédula de nadie. */
    @Test
    void losErroresDeLaBaseNoMuestranDatosDeClientes() throws Exception {
        crearAdmin();
        long usuario = jdbc.sql("SELECT id FROM usuarios").query(Long.class).single();
        String sql = "INSERT INTO clientes (cedula, nombres, apellidos, telefono, creado_por) VALUES (?, ?, ?, ?, ?)";
        Object[] fila = {"1098765432", "Participante", "De Prueba", "3001234567", usuario};
        plantilla.update(sql, fila);
        for (ThrowingCallable repetida : List.<ThrowingCallable>of(() -> plantilla.update(sql, fila),
                () -> plantilla.batchUpdate(sql, List.<Object[]>of(fila)))) {
            assertThatThrownBy(repetida).isInstanceOf(DuplicateKeyException.class)
                .satisfies(e -> {
                    StringWriter traza = new StringWriter();
                    e.printStackTrace(new PrintWriter(traza));
                    assertThat(traza.toString()).contains("uq_clientes_cedula").doesNotContain("1098765432")
                        .doesNotContain("De Prueba");
                });
        }
    }
}
