package com.tiqueo.firma;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.DatosRestaurados;
import com.tiqueo.firma.dominio.CodigoQr;
import com.tiqueo.firma.infra.ClavesFirmaJdbc;
import com.tiqueo.firma.infra.ClavesFirmaJdbc.Clave;

/**
 * Firma HMAC-SHA256 del QR de cada boleta (D-13, 04_ARQUITECTURA §6). Detecta boletas inventadas o con el
 * número, la cédula, el nombre o la copia alterados. No detecta una fotocopia exacta de una boleta legítima.
 */
@Service
public class FirmaService {

    /** La firma se trunca a 16 bytes (128 bits): suficiente y mantiene el QR pequeño. */
    private static final int BYTES_FIRMA = 16;
    private static final int LETRAS_FIRMA = 26;

    private final ClavesFirmaJdbc claves;
    private final Map<Long, byte[]> cache = new ConcurrentHashMap<>();

    FirmaService(ClavesFirmaJdbc claves) {
        this.claves = claves;
    }

    /** Resultado de verificar un QR. {@code codigo} está presente si el texto tenía el formato de Tiqueo. */
    public record Verificacion(Resultado resultado, Optional<CodigoQr> codigo) {

        public boolean valida() {
            return resultado == Resultado.VALIDA;
        }
    }

    public enum Resultado { VALIDA, FORMATO_INVALIDO, CLAVE_DESCONOCIDA, FIRMA_INVALIDA }

    /** Identificador de la clave con que se firman las boletas nuevas (la crea si no existe). */
    @Transactional
    public long claveActiva() {
        Clave clave = claves.activa();
        cache.putIfAbsent(clave.id(), clave.bytes());
        return clave.id();
    }

    /** Texto completo del QR, con su firma. */
    @Transactional(readOnly = true)
    public String codigo(CodigoQr datos) {
        byte[] clave = clave(datos.claveId()).orElseThrow(() ->
            new IllegalStateException("No existe la clave de firma " + datos.claveId()));
        return datos.conFirma(firmar(datos.textoFirmado(), clave));
    }

    @Transactional(readOnly = true)
    public Verificacion verificar(String texto) {
        Optional<CodigoQr.Leido> leido = CodigoQr.leer(texto);
        if (leido.isEmpty()) {
            return new Verificacion(Resultado.FORMATO_INVALIDO, Optional.empty());
        }
        CodigoQr codigo = leido.get().codigo();
        Optional<byte[]> clave = clave(codigo.claveId());
        if (clave.isEmpty()) {
            return new Verificacion(Resultado.CLAVE_DESCONOCIDA, Optional.of(codigo));
        }
        byte[] esperada = firmar(codigo.textoFirmado(), clave.get()).getBytes(StandardCharsets.US_ASCII);
        byte[] recibida = leido.get().firma().getBytes(StandardCharsets.US_ASCII);
        // Comparación en tiempo constante: no revela por el tiempo de respuesta cuántos caracteres coinciden.
        boolean coincide = MessageDigest.isEqual(esperada, recibida);
        return new Verificacion(coincide ? Resultado.VALIDA : Resultado.FIRMA_INVALIDA, Optional.of(codigo));
    }

    /** Un respaldo puede traer otra clave con el mismo identificador. */
    @EventListener(DatosRestaurados.class)
    void olvidarClaves() {
        cache.clear();
    }

    private Optional<byte[]> clave(long id) {
        byte[] enCache = cache.get(id);
        if (enCache != null) {
            return Optional.of(enCache);
        }
        Optional<Clave> leida = claves.porId(id);
        leida.ifPresent(c -> cache.put(c.id(), c.bytes()));
        return leida.map(Clave::bytes);
    }

    static String firmar(String texto, byte[] clave) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clave, "HmacSHA256"));
            byte[] completa = mac.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            // En base 32 (0-9 y A-V): solo letras y dígitos, 26 en total.
            String firma = new BigInteger(1, Arrays.copyOf(completa, BYTES_FIRMA)).toString(32).toUpperCase(Locale.ROOT);
            return "0".repeat(LETRAS_FIRMA - firma.length()) + firma;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 no disponible", e);
        }
    }
}
