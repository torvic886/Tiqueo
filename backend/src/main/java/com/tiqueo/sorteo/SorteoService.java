package com.tiqueo.sorteo;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.rifas.RifasService;
import com.tiqueo.rifas.RifasService.DetalleRifa;
import com.tiqueo.rifas.dominio.EstadoRifa;
import com.tiqueo.sorteo.ConsultaSorteo.BoletaRevisada;
import com.tiqueo.sorteo.ConsultaSorteo.EstadoSorteo;
import com.tiqueo.sorteo.ConsultaSorteo.PremioSorteo;
import com.tiqueo.sorteo.ConsultaSorteo.Revision;
import com.tiqueo.sorteo.dominio.Motivo;
import com.tiqueo.sorteo.infra.SorteoJdbc;

/** Sorteo con urna y registro de ganadores (RF-GAN, RN-GAN, 05_FLUJOS F5). Solo ADM (en el controlador). */
@Service
public class SorteoService {

    private static final String ENTIDAD = "RIFA";

    private final RifasService rifas;
    private final VerificacionService verificacion;
    private final SorteoJdbc sorteo;
    private final AuditoriaService auditoria;
    private final ActaSorteoPdf acta;
    private final Clock clock;

    SorteoService(RifasService rifas, VerificacionService verificacion, SorteoJdbc sorteo, AuditoriaService auditoria,
                  ActaSorteoPdf acta, Clock clock) {
        this.rifas = rifas;
        this.verificacion = verificacion;
        this.sorteo = sorteo;
        this.auditoria = auditoria;
        this.acta = acta;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public EstadoSorteo estado(long rifaId) {
        DetalleRifa rifa = rifas.detalle(rifaId);
        SorteoJdbc.Conteo conteo = sorteo.contarBoletas(rifaId);
        return new EstadoSorteo(rifa.id(), rifa.nombre(), rifa.estado().name(), rifa.fechaSorteo(),
            rifa.autorizacion(), conteo.vigentes(), conteo.anuladas(), sorteo.premios(rifaId),
            sorteo.eventos(rifaId));
    }

    /**
     * Revisa la boleta sacada de la urna. Si no puede ganar el premio, queda registrada para el acta
     * (devuelta si es de otro premio; rechazada en los demás casos). No registra al ganador.
     */
    @Transactional
    public Revision validar(long rifaId, long premioId, String lectura) {
        rifas.verificarCerradaParaSorteo(rifaId);
        PremioSorteo premio = premioPorSortear(rifaId, premioId);
        Revision revision = paraPremio(verificacion.revisar(lectura, rifaId), premioId);
        if (revision.motivo() != Motivo.VALIDA) {
            auditoria.registrar(revision.motivo() == Motivo.OTRO_PREMIO ? "SORTEO_BOLETA_DEVUELTA"
                : "SORTEO_BOLETA_RECHAZADA", ENTIDAD, rifaId, evento(premio, revision));
        }
        return revision;
    }

    /**
     * Registra al ganador. Repite todas las comprobaciones con la rifa y la boleta bloqueadas: nunca confía en
     * una validación anterior. Con el último premio, la rifa queda SORTEADA (RF-GAN-06).
     */
    @Transactional
    public EstadoSorteo registrarGanador(long rifaId, long premioId, String lectura) {
        rifas.bloquearParaSorteo(rifaId);
        PremioSorteo premio = premioPorSortear(rifaId, premioId);
        verificacion.numeroDe(lectura).ifPresent(numero -> sorteo.bloquearBoleta(rifaId, numero));
        Revision revision = paraPremio(verificacion.revisar(lectura, rifaId), premioId);
        if (revision.motivo() != Motivo.VALIDA) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "BOLETA_NO_GANADORA", revision.mensaje());
        }
        BoletaRevisada boleta = revision.boleta();
        sorteo.insertarGanador(boleta, boleta.copiaVigente(), revision.conQr(), SesionActual.usuarioIdObligatorio(),
            clock.instant());
        Map<String, Object> detalle = evento(premio, revision);
        detalle.put("clienteId", boleta.clienteId());
        auditoria.registrar("GANADOR_REGISTRADO", ENTIDAD, rifaId, detalle);

        // Un premio sin boletas vigentes no puede tener ganador: no impide terminar el sorteo.
        List<PremioSorteo> premios = sorteo.premios(rifaId);
        if (premios.stream().allMatch(p -> p.ganador() != null || p.boletas() == 0)) {
            rifas.marcarSorteada(rifaId);
        }
        return estado(rifaId);
    }

    /** Acta en PDF (RF-GAN-07), cuando el sorteo terminó. */
    @Transactional(readOnly = true)
    public byte[] acta(long rifaId) {
        EstadoSorteo estado = estado(rifaId);
        if (!EstadoRifa.SORTEADA.name().equals(estado.estado())) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "SORTEO_SIN_TERMINAR",
                "El acta está disponible cuando todos los premios tienen ganador.");
        }
        return acta.generar(estado, clock.instant());
    }

    private PremioSorteo premioPorSortear(long rifaId, long premioId) {
        PremioSorteo premio = sorteo.premios(rifaId).stream().filter(p -> p.id() == premioId).findFirst()
            .orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND, "PREMIO_NO_ENCONTRADO",
                "El premio no existe en esta rifa."));
        if (premio.ganador() != null) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PREMIO_CON_GANADOR",
                "El premio «" + premio.nombre() + "» ya tiene ganador.");
        }
        return premio;
    }

    /** RN-GAN-02: una boleta solo gana el premio impreso en ella. */
    private static Revision paraPremio(Revision r, long premioId) {
        if (r.motivo() != Motivo.VALIDA || r.boleta().premioId() == premioId) {
            return r;
        }
        return new Revision(Motivo.OTRO_PREMIO, "Esta boleta es del premio «" + r.boleta().premio()
            + "»: devuélvala a la urna.", r.conQr(), r.numero(), r.copia(), r.boleta());
    }

    private static Map<String, Object> evento(PremioSorteo premio, Revision revision) {
        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("numero", revision.numero());
        detalle.put("premioId", premio.id());
        detalle.put("premio", premio.nombre());
        if (revision.motivo() != Motivo.VALIDA) {
            detalle.put("motivo", revision.motivo().name());
        }
        detalle.put("conQr", revision.conQr());
        return detalle;
    }
}
