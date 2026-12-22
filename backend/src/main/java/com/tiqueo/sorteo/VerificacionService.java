package com.tiqueo.sorteo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.firma.FirmaService;
import com.tiqueo.firma.FirmaService.Resultado;
import com.tiqueo.firma.FirmaService.Verificacion;
import com.tiqueo.firma.dominio.CodigoQr;
import com.tiqueo.sorteo.ConsultaSorteo.BoletaRevisada;
import com.tiqueo.sorteo.ConsultaSorteo.Revision;
import com.tiqueo.sorteo.dominio.Motivo;
import com.tiqueo.sorteo.infra.SorteoJdbc;

/**
 * Comprueba si una boleta es auténtica y vigente: firma, existencia, anulación y copia (RF-GAN-03, RF-GAN-08).
 * Lo usan el sorteo y la pantalla "Verificar boleta".
 */
@Service
public class VerificacionService {

    private static final int LARGO_MAXIMO = 300;

    private final FirmaService firma;
    private final SorteoJdbc sorteo;
    private final AuditoriaService auditoria;

    VerificacionService(FirmaService firma, SorteoJdbc sorteo, AuditoriaService auditoria) {
        this.firma = firma;
        this.sorteo = sorteo;
        this.auditoria = auditoria;
    }

    /** Verifica el QR de una boleta de cualquier rifa. No cambia nada; queda en la auditoría (05_FLUJOS F10). */
    @Transactional
    public Revision verificar(String qr) {
        String texto = limpiar(qr, "qr", "Escanee el código QR de la boleta.");
        if (esNumero(texto)) {
            throw ErrorNegocio.validacion(Map.of("qr",
                "El número solo no permite comprobar la firma. Escanee el código QR de la boleta."));
        }
        Revision revision = revisarQr(texto, null);
        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("resultado", revision.motivo().name());
        detalle.put("numero", revision.numero());
        auditoria.registrar("BOLETA_VERIFICADA", "BOLETA", revision.boleta() == null ? null : revision.boleta().id(),
            detalle);
        return revision;
    }

    /** Revisa una boleta de la rifa que se sortea, a partir del QR o del número digitado. */
    Revision revisar(String lectura, long rifaId) {
        String texto = limpiar(lectura, "lectura", "Escanee la boleta o digite su número.");
        if (!esNumero(texto)) {
            return revisarQr(texto, rifaId);
        }
        if (texto.length() > 18) {
            throw ErrorNegocio.validacion(Map.of("lectura", "El número de la boleta es demasiado largo."));
        }
        long numero = Long.parseLong(texto);
        return comprobar(sorteo.boleta(rifaId, numero), false, numero, null);
    }

    /** Número que contiene la lectura, para bloquear la boleta antes de revisarla. */
    Optional<Long> numeroDe(String lectura) {
        String texto = lectura == null ? "" : lectura.strip();
        return esNumero(texto) && texto.length() <= 18 ? Optional.of(Long.valueOf(texto))
            : CodigoQr.leer(texto).map(l -> l.codigo().numero());
    }

    private Revision revisarQr(String texto, Long rifaEsperada) {
        Verificacion v = firma.verificar(texto);
        if (v.resultado() == Resultado.FORMATO_INVALIDO) {
            return new Revision(Motivo.NO_ES_TIQUEO, "Boleta no válida: el código no corresponde a Tiqueo.", true,
                null, null, null);
        }
        CodigoQr codigo = v.codigo().orElseThrow();
        if (!v.valida()) {
            return new Revision(Motivo.FIRMA_INVALIDA,
                "Boleta no válida: la firma no coincide. Puede ser una falsificación.", true, codigo.numero(),
                codigo.copia(), null);
        }
        if (rifaEsperada != null && codigo.rifaId() != rifaEsperada) {
            return new Revision(Motivo.OTRA_RIFA, "Esta boleta es de otra rifa.", true, codigo.numero(),
                codigo.copia(), null);
        }
        return comprobar(sorteo.boleta(codigo.rifaId(), codigo.numero()), true, codigo.numero(), codigo.copia());
    }

    private static Revision comprobar(Optional<BoletaRevisada> encontrada, boolean conQr, long numero, Integer copia) {
        String visible = "%06d".formatted(numero);
        if (encontrada.isEmpty()) {
            return new Revision(Motivo.NO_EXISTE, "La boleta " + visible + " no existe.", conQr, numero, copia, null);
        }
        BoletaRevisada boleta = encontrada.get();
        if (boleta.anulada()) {
            return new Revision(Motivo.ANULADA, "La boleta " + visible + " está ANULADA.", conQr, numero, copia,
                boleta);
        }
        if (copia != null && copia != boleta.copiaVigente()) {
            return new Revision(Motivo.COPIA_SUPERADA, "Esta es la copia " + copia + " de la boleta " + visible
                + "; la válida es la copia " + boleta.copiaVigente() + ".", conQr, numero, copia, boleta);
        }
        return new Revision(Motivo.VALIDA, "Boleta válida.", conQr, numero, copia, boleta);
    }

    private static String limpiar(String texto, String campo, String siFalta) {
        String limpio = texto == null ? "" : texto.strip();
        if (limpio.isEmpty()) {
            throw ErrorNegocio.validacion(Map.of(campo, siFalta));
        }
        if (limpio.length() > LARGO_MAXIMO) {
            throw ErrorNegocio.validacion(Map.of(campo, "El código es demasiado largo para ser de Tiqueo."));
        }
        return limpio;
    }

    private static boolean esNumero(String texto) {
        return texto.matches("[0-9]+");
    }
}
