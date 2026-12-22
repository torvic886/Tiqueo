package com.tiqueo.configuracion.infra;

import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Tabla {@code configuracion}: una fila por ajuste (03_MODELO_DATOS §3.13). */
@Repository
public class ConfiguracionJdbc {

    private static final String LOGO = "logo";

    private final JdbcClient jdbc;
    private final Clock clock;

    ConfiguracionJdbc(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Ajustes de texto; no incluye los que están vacíos. */
    public Map<String, String> textos() {
        Map<String, String> textos = new HashMap<>();
        jdbc.sql("SELECT clave, valor_texto FROM configuracion WHERE valor_texto IS NOT NULL")
            .query(fila -> {
                textos.put(fila.getString(1), fila.getString(2));
            });
        return textos;
    }

    public void guardarTexto(String clave, String valor, Long usuarioId) {
        guardar(clave, valor, null, usuarioId);
    }

    public Optional<byte[]> logo() {
        return jdbc.sql("SELECT valor_binario FROM configuracion WHERE clave = ? AND valor_binario IS NOT NULL")
            .param(LOGO).query(byte[].class).optional();
    }

    /** Cuándo se cambió el logo; vacío si no hay. Sirve de versión para no usar una copia vieja. */
    public Optional<Instant> fechaLogo() {
        return jdbc.sql("SELECT actualizado_en FROM configuracion WHERE clave = ? AND valor_binario IS NOT NULL")
            .param(LOGO).query((f, n) -> f.getTimestamp(1).toInstant()).optional();
    }

    /** @param png {@code null} para quitar el logo */
    public void guardarLogo(byte[] png, Long usuarioId) {
        guardar(LOGO, null, png, usuarioId);
    }

    private void guardar(String clave, String texto, byte[] binario, Long usuarioId) {
        jdbc.sql("""
                INSERT INTO configuracion (clave, valor_texto, valor_binario, actualizado_en, actualizado_por)
                VALUES (:clave, :texto, :binario, :ahora, :usuario)
                ON CONFLICT (clave) DO UPDATE SET valor_texto = excluded.valor_texto,
                    valor_binario = excluded.valor_binario, actualizado_en = excluded.actualizado_en,
                    actualizado_por = excluded.actualizado_por""")
            .param("clave", clave).param("texto", texto, Types.VARCHAR).param("binario", binario, Types.BINARY)
            .param("ahora", OffsetDateTime.now(clock)).param("usuario", usuarioId, Types.BIGINT).update();
    }

    /** Nombre de acceso de un usuario, para reconocerlo después de restaurar otra base. */
    public Optional<String> usuario(Long id) {
        return jdbc.sql("SELECT usuario FROM usuarios WHERE id = ?").param(id).query(String.class).optional();
    }

    public Optional<Long> idDeUsuario(String usuario) {
        return jdbc.sql("SELECT id FROM usuarios WHERE usuario = ?").param(usuario).query(Long.class).optional();
    }
}
