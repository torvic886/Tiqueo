package com.tiqueo.entregas;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.entregas.ConsultaBoletas.BoletasRifa;
import com.tiqueo.entregas.ConsultaBoletas.Contadores;
import com.tiqueo.entregas.ConsultaBoletas.DetalleBoleta;
import com.tiqueo.entregas.ConsultaBoletas.FilaHistorial;
import com.tiqueo.entregas.ConsultaBoletas.Filtros;
import com.tiqueo.entregas.ConsultaBoletas.FiltroEstado;
import com.tiqueo.entregas.ConsultaBoletas.PaginaBoletas;
import com.tiqueo.entregas.ConsultaBoletas.PaginaEntregas;
import com.tiqueo.entregas.infra.HistorialJdbc;
import com.tiqueo.impresion.ImpresionService;
import com.tiqueo.impresion.ImpresionService.EstadoImpresion;

/** Historial de boletas y entregas, y anulación (RF-HIS, RN-ANU). El OPE solo ve lo que él entregó. */
@Service
public class BoletasService {

    private static final int MAXIMO_MOTIVO = 300;
    private static final int MAXIMO_MOTIVO_REIMPRESION = 200;
    private static final int MAXIMO_PAGINA = 100;

    private final HistorialJdbc historial;
    private final ImpresionService impresion;
    private final AuditoriaService auditoria;

    BoletasService(HistorialJdbc historial, ImpresionService impresion, AuditoriaService auditoria) {
        this.historial = historial;
        this.impresion = impresion;
        this.auditoria = auditoria;
    }

    @Transactional(readOnly = true)
    public PaginaBoletas boletas(Filtros solicitados, FiltroEstado estado, int pagina, int tamano) {
        Filtros filtros = preparar(solicitados);
        int limite = Math.clamp(tamano, 1, MAXIMO_PAGINA);
        int actual = Math.max(pagina, 0);
        Contadores contadores = historial.contarBoletas(filtros);
        List<FilaHistorial> filas = historial.boletas(filtros, estado, limite, (long) actual * limite);
        Map<Long, EstadoImpresion> estados = impresion.estados(filas.stream().map(FilaHistorial::id).toList());
        List<FilaHistorial> conImpresion = filas.stream()
            .map(f -> new FilaHistorial(f.id(), f.numero(), f.rifaId(), f.rifa(), f.premio(), f.clienteId(),
                f.cedula(), f.cliente(), f.usuario(), f.creadoEn(), f.copia(), f.estado(), estados.get(f.id())))
            .toList();
        long total = switch (estado) {
            case TODAS -> contadores.total();
            case EMITIDAS -> contadores.emitidas();
            case ANULADAS -> contadores.anuladas();
        };
        return new PaginaBoletas(conImpresion, total, actual, limite, contadores);
    }

    /** Cuántas boletas tiene el cliente en cada rifa (RF-CLI-05). El OPE cuenta solo las que él entregó. */
    @Transactional(readOnly = true)
    public List<BoletasRifa> porRifa(long clienteId) {
        return historial.porRifa(clienteId, usuarioVisible());
    }

    @Transactional(readOnly = true)
    public PaginaEntregas entregas(Filtros solicitados, int pagina, int tamano) {
        Filtros filtros = preparar(solicitados);
        int limite = Math.clamp(tamano, 1, MAXIMO_PAGINA);
        int actual = Math.max(pagina, 0);
        return new PaginaEntregas(historial.entregas(filtros, limite, (long) actual * limite),
            historial.contarEntregas(filtros), actual, limite);
    }

    @Transactional(readOnly = true)
    public DetalleBoleta detalle(long id) {
        DetalleBoleta b = historial.detalle(id, usuarioVisible()).orElseThrow(BoletasService::noEncontrada);
        return new DetalleBoleta(b.id(), b.numero(), b.estado(), b.copia(), b.rifaId(), b.rifa(), b.premio(),
            b.clienteId(), b.cedula(), b.cliente(), b.entregaId(), b.entregaCantidad(), b.entregaDesde(),
            b.entregaHasta(), b.usuario(), b.creadoEn(), b.anulacion(), b.ganadora(), impresion.trabajos(id));
    }

    /**
     * Anula una boleta (RF-HIS-03). No se puede deshacer y su número no se reutiliza (RN-ANU-01, RN-NUM-02).
     * Una boleta ganadora no se anula (RN-ANU-02).
     */
    @Transactional
    public DetalleBoleta anular(long id, String motivoSolicitado) {
        String motivo = motivoSolicitado == null ? "" : motivoSolicitado.strip().replaceAll("\\s+", " ");
        if (motivo.isEmpty()) {
            throw ErrorNegocio.validacion(Map.of("motivo", "Escriba el motivo de la anulación."));
        }
        if (motivo.length() > MAXIMO_MOTIVO) {
            throw ErrorNegocio.validacion(Map.of("motivo", "Máximo " + MAXIMO_MOTIVO + " caracteres."));
        }
        DetalleBoleta boleta = historial.detalle(id, usuarioVisible()).orElseThrow(BoletasService::noEncontrada);
        if (historial.bloquearYVerSiGano(id)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "BOLETA_GANADORA",
                "La boleta ganó un premio: no se puede anular.");
        }
        if (!historial.marcarAnulada(id)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "BOLETA_YA_ANULADA", "La boleta ya estaba anulada.");
        }
        historial.insertarAnulacion(id, motivo, SesionActual.usuarioIdObligatorio());
        impresion.cancelar(id, "La boleta se anuló antes de imprimirse.");

        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("rifaId", boleta.rifaId());
        evento.put("numero", boleta.numero());
        evento.put("clienteId", boleta.clienteId());
        evento.put("motivo", motivo);
        auditoria.registrar("BOLETA_ANULADA", "BOLETA", id, evento);
        return detalle(id);
    }

    /**
     * Reimprime una boleta dañada con el mismo número (RF-PRN-05). La copia nueva reemplaza a la anterior, que deja
     * de valer en el sorteo (RN-PRN-03); por eso se exige haber retirado el papel dañado.
     */
    @Transactional
    public DetalleBoleta reimprimir(long id, String motivoSolicitado, boolean retirada) {
        String motivo = motivoSolicitado == null ? "" : motivoSolicitado.strip().replaceAll("\\s+", " ");
        Map<String, String> errores = new LinkedHashMap<>();
        if (motivo.isEmpty() || motivo.length() > MAXIMO_MOTIVO_REIMPRESION) {
            errores.put("motivo", "Escriba el motivo, de hasta " + MAXIMO_MOTIVO_REIMPRESION + " caracteres.");
        }
        if (!retirada) {
            errores.put("retirada", "Confirme que retiró la boleta dañada.");
        }
        if (!errores.isEmpty()) {
            throw ErrorNegocio.validacion(errores);
        }
        DetalleBoleta boleta = historial.detalle(id, usuarioVisible()).orElseThrow(BoletasService::noEncontrada);
        // Con la boleta bloqueada, dos solicitudes simultáneas no crean dos copias.
        historial.bloquearYVerSiGano(id);
        if (historial.rifaTerminada(boleta.rifaId())) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RIFA_TERMINADA",
                "La rifa ya se sorteó o se canceló: sus boletas no se reimprimen.");
        }
        if (impresion.sinTerminar(id)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "BOLETA_EN_COLA",
                "La boleta todavía está en la cola de impresión. Espere a que salga.");
        }
        int copia = historial.nuevaCopia(id).orElseThrow(() -> new ErrorNegocio(HttpStatus.CONFLICT,
            "BOLETA_YA_ANULADA", "La boleta está anulada: no se puede reimprimir."));
        impresion.encolarReimpresion(id, copia, motivo, SesionActual.usuarioIdObligatorio());

        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("rifaId", boleta.rifaId());
        evento.put("numero", boleta.numero());
        evento.put("copia", copia);
        evento.put("motivo", motivo);
        auditoria.registrar("BOLETA_REIMPRESA", "BOLETA", id, evento);
        return detalle(id);
    }

    /** Aplica la visibilidad del rol y descarta búsquedas que no son un número ni una cédula. */
    private static Filtros preparar(Filtros f) {
        String digitos = f.numeroOCedula() == null ? "" : f.numeroOCedula().replaceAll("\\D", "");
        if (digitos.length() > 18) {
            throw ErrorNegocio.validacion(Map.of("q", "Escriba un número de boleta o una cédula."));
        }
        Long soloUsuario = usuarioVisible();
        return new Filtros(f.rifaId(), f.premioId(), f.clienteId(), soloUsuario == null ? f.usuarioId() : soloUsuario,
            digitos.isEmpty() ? null : digitos, f.desde(), f.hasta());
    }

    /** {@code null} para el ADM (ve todo); para el OPE, su propio identificador. */
    private static Long usuarioVisible() {
        return SesionActual.esAdministrador() ? null : SesionActual.usuarioIdObligatorio();
    }

    private static ErrorNegocio noEncontrada() {
        return new ErrorNegocio(HttpStatus.NOT_FOUND, "BOLETA_NO_ENCONTRADA", "La boleta no existe.");
    }
}
