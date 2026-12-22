package com.tiqueo.impresion;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.impresion.AgenteService.Latido;
import com.tiqueo.impresion.ColaImpresion.AjustesImpresora;
import com.tiqueo.impresion.ColaImpresion.EstadoImpresora;
import com.tiqueo.impresion.ColaImpresion.FilaTrabajo;
import com.tiqueo.impresion.ColaImpresion.FiltrosCola;
import com.tiqueo.impresion.ColaImpresion.PaginaTrabajos;
import com.tiqueo.impresion.ColaImpresion.Situacion;
import com.tiqueo.impresion.infra.TrabajosJdbc;

/** Cola de impresión para las personas (RF-PRN-04 a 09). El OPE solo ve y reintenta lo que él entregó. */
@Service
public class ColaService {

    private static final int MAXIMO_PAGINA = 100;

    private final TrabajosJdbc trabajos;
    private final AgenteService agente;
    private final AuditoriaService auditoria;
    private final Clock clock;

    ColaService(TrabajosJdbc trabajos, AgenteService agente, AuditoriaService auditoria, Clock clock) {
        this.trabajos = trabajos;
        this.agente = agente;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public EstadoImpresora estado() {
        Optional<Latido> latido = agente.conectado();
        String impresora = agente.impresora();
        boolean simulacion = latido.map(Latido::simulacion).orElse(false);
        Situacion situacion;
        String detalle = null;
        if (latido.isEmpty()) {
            situacion = Situacion.SIN_AGENTE;
            detalle = "El agente de impresión no responde. Las boletas esperan en la cola.";
        } else if (impresora.isEmpty() && !simulacion) {
            situacion = Situacion.SIN_ELEGIR;
            detalle = "Falta elegir la impresora en Configuración.";
        } else if (latido.get().problema() != null) {
            situacion = Situacion.CON_PROBLEMA;
            detalle = latido.get().problema();
        } else {
            situacion = Situacion.LISTA;
        }
        return new EstadoImpresora(situacion, simulacion ? "Simulación" : impresora, detalle, simulacion,
            trabajos.enCola(), trabajos.fallidas());
    }

    @Transactional(readOnly = true)
    public AjustesImpresora ajustes() {
        Optional<Latido> latido = agente.conectado();
        return new AjustesImpresora(estado(), latido.map(Latido::impresoras).orElse(List.of()),
            latido.map(Latido::version).orElse(null));
    }

    @Transactional
    public AjustesImpresora elegirImpresora(String nombre) {
        List<String> disponibles = agente.conectado().map(Latido::impresoras).orElse(List.of());
        if (nombre == null || !disponibles.contains(nombre)) {
            throw ErrorNegocio.validacion(Map.of("impresora", "Elija una de las impresoras instaladas en Windows."));
        }
        String anterior = agente.impresora();
        agente.elegirImpresora(nombre);
        auditoria.registrar("IMPRESORA_ELEGIDA", "CONFIGURACION", null, Map.of("antes", anterior, "despues", nombre));
        return ajustes();
    }

    public void renovarToken() {
        agente.renovarToken();
        auditoria.registrar("TOKEN_AGENTE_RENOVADO", "CONFIGURACION", null, Map.of());
    }

    @Transactional(readOnly = true)
    public PaginaTrabajos buscar(FiltrosCola f, int pagina, int tamano) {
        String digitos = f.numeroOCedula() == null ? "" : f.numeroOCedula().replaceAll("\\D", "");
        if (digitos.length() > 18) {
            throw ErrorNegocio.validacion(Map.of("q", "Escriba un número de boleta o una cédula."));
        }
        FiltrosCola filtros = new FiltrosCola(f.rifaId(), f.estado(), f.tipo(), digitos.isEmpty() ? null : digitos,
            f.desde(), f.hasta());
        int limite = Math.clamp(tamano, 1, MAXIMO_PAGINA);
        int actual = Math.max(pagina, 0);
        return new PaginaTrabajos(trabajos.buscar(filtros, usuarioVisible(), limite, (long) actual * limite),
            trabajos.contar(filtros, usuarioVisible()), actual, limite);
    }

    /** Devuelve a la cola una boleta que falló: mismo número y misma copia (RF-PRN-04). */
    @Transactional
    public FilaTrabajo reintentar(long id) {
        visible(id);
        if (!trabajos.reintentar(id)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "TRABAJO_NO_REINTENTABLE",
                "Ya no se puede reintentar: la boleta se imprimió, se anuló o tiene una copia más reciente.");
        }
        auditoria.registrar("IMPRESION_REINTENTADA", "TRABAJO", id, Map.of());
        return visible(id);
    }

    /** La boleta figuraba como fallida, pero el papel sí salió. */
    @Transactional
    public FilaTrabajo darPorImpresa(long id) {
        visible(id);
        if (!trabajos.darPorImpreso(id)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "TRABAJO_NO_FALLIDO", "La boleta ya no figura como fallida.");
        }
        auditoria.registrar("IMPRESION_CONFIRMADA", "TRABAJO", id, Map.of());
        return visible(id);
    }

    /** Cancela todo lo que espera en la cola. Las boletas siguen vigentes y se pueden reintentar. */
    @Transactional
    public int vaciar() {
        int cancelados = trabajos.cancelar(null, false, "Un administrador vació la cola.", clock.instant());
        auditoria.registrar("COLA_VACIADA", "TRABAJO", null, Map.of("trabajos", cancelados));
        return cancelados;
    }

    /** Boleta de muestra que no consume números (RF-PRN-09). */
    @Transactional
    public FilaTrabajo prueba() {
        long id = trabajos.encolarPrueba(SesionActual.usuarioIdObligatorio());
        auditoria.registrar("PRUEBA_IMPRESORA", "TRABAJO", id, Map.of());
        return visible(id);
    }

    /** Para seguir una prueba o un reintento hasta que termine. */
    @Transactional(readOnly = true)
    public FilaTrabajo trabajo(long id) {
        return visible(id);
    }

    private FilaTrabajo visible(long id) {
        return trabajos.trabajo(id, usuarioVisible()).orElseThrow(() ->
            new ErrorNegocio(HttpStatus.NOT_FOUND, "TRABAJO_NO_ENCONTRADO", "El trabajo de impresión no existe."));
    }

    private static Long usuarioVisible() {
        return SesionActual.esAdministrador() ? null : SesionActual.usuarioIdObligatorio();
    }
}
