package com.tiqueo.rifas;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.rifas.dominio.DatosPremio;
import com.tiqueo.rifas.dominio.DatosRifa;
import com.tiqueo.rifas.dominio.EstadoRifa;
import com.tiqueo.rifas.dominio.ImagenPremio;
import com.tiqueo.rifas.dominio.Premio;
import com.tiqueo.rifas.dominio.Rifa;
import com.tiqueo.rifas.infra.BoletasDeRifaJdbc;
import com.tiqueo.rifas.infra.GanadoresDeRifaJdbc;
import com.tiqueo.rifas.infra.PremioRepository;
import com.tiqueo.rifas.infra.PremiosJdbc;
import com.tiqueo.rifas.infra.RifaRepository;

/**
 * Rifas y premios (RF-RIF, RN-RIF). Todos consultan; solo el administrador crea, edita y cambia estados
 * (la restricción de rol está en el controlador).
 */
@Service
public class RifasService {

    static final String ENTIDAD_RIFA = "RIFA";
    static final String ENTIDAD_PREMIO = "PREMIO";

    private final RifaRepository rifas;
    private final PremioRepository premios;
    private final BoletasDeRifaJdbc boletas;
    private final PremiosJdbc premiosJdbc;
    private final GanadoresDeRifaJdbc ganadores;
    private final AuditoriaService auditoria;
    private final Clock clock;

    RifasService(RifaRepository rifas, PremioRepository premios, BoletasDeRifaJdbc boletas,
                 PremiosJdbc premiosJdbc, GanadoresDeRifaJdbc ganadores, AuditoriaService auditoria, Clock clock) {
        this.boletas = boletas;
        this.premiosJdbc = premiosJdbc;
        this.ganadores = ganadores;
        this.rifas = rifas;
        this.premios = premios;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** Rifa en una lista: datos básicos y cantidad de premios vigentes. */
    public record ResumenRifa(Long id, String nombre, LocalDate fechaSorteo, String autorizacion, EstadoRifa estado,
                              long premios, long ultimoNumero) {
    }

    public record VistaPremio(Long id, int orden, String nombre, String descripcion, boolean retirado,
                              boolean conImagen, int version) {
    }

    /** Boletas de la rifa (RF-RIF-06). {@code entregadas} incluye las anuladas. */
    public record Resumen(long entregadas, long anuladas, long participantes, List<BoletasPremio> premios) {
    }

    public record BoletasPremio(long premioId, long entregadas, long anuladas) {
    }

    /**
     * Ficha de una rifa. {@code transiciones} son los estados a los que el administrador puede llevarla y
     * {@code tieneBoletas} indica que ya se entregaron boletas (D-24).
     */
    public record DetalleRifa(Long id, String nombre, String descripcion, LocalDate fechaSorteo, String autorizacion,
                              EstadoRifa estado, long ultimoNumero, boolean tieneBoletas, Instant creadoEn,
                              Instant actualizadoEn, int version, List<VistaPremio> premios,
                              List<EstadoRifa> transiciones) {
    }

    @Transactional(readOnly = true)
    public List<ResumenRifa> listar() {
        return resumir(rifas.findAllByOrderByFechaSorteoDescIdDesc());
    }

    /** Rifas en las que hoy se pueden entregar boletas, para el selector de rifa activa (RF-RIF-05). */
    @Transactional(readOnly = true)
    public List<ResumenRifa> activas() {
        return resumir(rifas.findByEstadoInOrderByFechaSorteoAscIdAsc(EnumSet.of(EstadoRifa.ACTIVA)));
    }

    @Transactional(readOnly = true)
    public DetalleRifa detalle(Long id) {
        return detalleDe(obtener(id));
    }

    /** Solo cantidades, sin datos de participantes: también lo ve el operador. */
    @Transactional(readOnly = true)
    public Resumen resumen(Long id) {
        obtener(id);
        return boletas.resumen(id);
    }

    @Transactional(readOnly = true)
    public Optional<byte[]> imagenPremio(Long rifaId, Long premioId) {
        return premiosJdbc.imagen(rifaId, premioId);
    }

    @Transactional
    public DetalleRifa crear(DatosRifa datosSinNormalizar) {
        DatosRifa datos = validados(datosSinNormalizar);
        Rifa rifa = rifas.saveAndFlush(new Rifa(datos, SesionActual.usuarioIdObligatorio(), clock.instant()));
        auditoria.registrar("RIFA_CREADA", ENTIDAD_RIFA, rifa.getId(), Map.of("nombre", rifa.getNombre()));
        return detalleDe(rifa);
    }

    /**
     * Edita la rifa (RF-RIF-04). Con boletas entregadas no cambia la autorización, que va impresa en las
     * boletas; el nombre y la fecha sí, y la auditoría guarda el valor anterior y el nuevo.
     */
    @Transactional
    public DetalleRifa actualizar(Long id, DatosRifa datosSinNormalizar, int versionEsperada) {
        DatosRifa datos = validados(datosSinNormalizar);
        Rifa rifa = obtener(id);
        verificarVersion(rifa.getVersion(), versionEsperada);
        verificarEditable(rifa);
        if (rifa.tieneBoletas() && !Objects.equals(rifa.getAutorizacion(), datos.autorizacion())) {
            throw ErrorNegocio.validacion(Map.of("autorizacion",
                "La autorización ya está impresa en las boletas entregadas; no se puede cambiar."));
        }
        Map<String, Object> antes = valores(rifa);
        List<String> cambios = rifa.actualizar(datos, clock.instant());
        if (!cambios.isEmpty()) {
            auditoria.registrar("RIFA_EDITADA", ENTIDAD_RIFA, id, cambiosDe(cambios, antes, valores(rifa)));
        }
        rifas.flush();
        return detalleDe(rifa);
    }

    /** Cambia el estado según RN-RIF-02. Cancelar una rifa con boletas exige un motivo (05_FLUJOS F7). */
    @Transactional
    public DetalleRifa cambiarEstado(Long id, EstadoRifa nuevo, String motivo, int versionEsperada) {
        // Bloquea la rifa: no se puede reabrir mientras se registra un ganador.
        Rifa rifa = rifas.bloquear(id).orElseThrow(RifasService::rifaNoEncontrada);
        verificarVersion(rifa.getVersion(), versionEsperada);
        EstadoRifa actual = rifa.getEstado();
        if (!actual.transicionesManuales().contains(nuevo)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "TRANSICION_INVALIDA", nuevo == EstadoRifa.SORTEADA
                ? "La rifa queda sorteada cuando se registra el ganador de todos sus premios."
                : "Una rifa " + actual.etiqueta() + " no puede quedar " + nuevo.etiqueta() + ".");
        }
        if (nuevo == EstadoRifa.ACTIVA && ganadores.tieneGanadores(id)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RIFA_CON_GANADORES",
                "El sorteo ya empezó: la rifa tiene ganadores y no se puede reabrir.");
        }
        if (nuevo == EstadoRifa.ACTIVA && premios.contarVigentes(id) == 0) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RIFA_SIN_PREMIOS",
                "Agregue al menos un premio antes de activar la rifa.");
        }
        String motivoLimpio = motivo == null ? "" : motivo.strip();
        if (nuevo == EstadoRifa.CANCELADA && rifa.tieneBoletas() && motivoLimpio.isEmpty()) {
            throw ErrorNegocio.validacion(Map.of("motivo", "Escriba el motivo de la cancelación."));
        }
        if (motivoLimpio.length() > 300) {
            throw ErrorNegocio.validacion(Map.of("motivo", "Máximo 300 caracteres."));
        }
        rifa.cambiarEstado(nuevo, clock.instant());
        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("desde", actual.name());
        detalle.put("hacia", nuevo.name());
        if (!motivoLimpio.isEmpty()) {
            detalle.put("motivo", motivoLimpio);
        }
        auditoria.registrar(accionDe(actual, nuevo), ENTIDAD_RIFA, id, detalle);
        rifas.flush();
        return detalleDe(rifa);
    }

    @Transactional
    public DetalleRifa agregarPremio(Long rifaId, DatosPremio datosSinNormalizar) {
        DatosPremio datos = validados(datosSinNormalizar);
        // Bloquea la rifa: dos administradores que agregan premios a la vez no reciben el mismo orden.
        Rifa rifa = rifas.bloquear(rifaId).orElseThrow(RifasService::rifaNoEncontrada);
        verificarEditable(rifa);
        short orden = (short) (premios.ultimoOrden(rifaId) + 1);
        Premio premio;
        try {
            premio = premios.saveAndFlush(new Premio(rifaId, datos, orden, clock.instant()));
        } catch (DataIntegrityViolationException carrera) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CONFLICTO_EDICION",
                "Otro administrador modificó los premios; recargue.");
        }
        auditoria.registrar("PREMIO_CREADO", ENTIDAD_PREMIO, premio.getId(),
            Map.of("rifaId", rifaId, "nombre", premio.getNombre()));
        return detalleDe(rifa);
    }

    /** Renombra un premio (RN-RIF-04). La auditoría guarda el valor anterior y el nuevo (RF-RIF-04). */
    @Transactional
    public DetalleRifa actualizarPremio(Long rifaId, Long premioId, DatosPremio datosSinNormalizar,
                                        int versionEsperada) {
        DatosPremio datos = validados(datosSinNormalizar);
        Rifa rifa = obtener(rifaId);
        verificarEditable(rifa);
        Premio premio = premioDe(rifaId, premioId);
        verificarVersion(premio.getVersion(), versionEsperada);
        Map<String, Object> antes = valores(premio);
        List<String> cambios = premio.actualizar(datos, clock.instant());
        if (!cambios.isEmpty()) {
            Map<String, Object> detalle = cambiosDe(cambios, antes, valores(premio));
            detalle.put("rifaId", rifaId);
            auditoria.registrar("PREMIO_EDITADO", ENTIDAD_PREMIO, premioId, detalle);
        }
        premios.flush();
        return detalleDe(rifa);
    }

    /**
     * Retira un premio: deja de ofrecerse en Generar. Una rifa activa o cerrada no puede quedarse sin premios.
     * Desde F5, un premio con boletas no se puede retirar (RN-RIF-04).
     */
    @Transactional
    public DetalleRifa retirarPremio(Long rifaId, Long premioId, int versionEsperada) {
        Rifa rifa = rifas.bloquear(rifaId).orElseThrow(RifasService::rifaNoEncontrada);
        verificarEditable(rifa);
        Premio premio = premioDe(rifaId, premioId);
        verificarVersion(premio.getVersion(), versionEsperada);
        if (premio.isRetirado()) {
            return detalleDe(rifa);
        }
        if (boletas.premioConBoletas(premioId)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PREMIO_CON_BOLETAS",
                "El premio ya tiene boletas entregadas: no se puede retirar, solo renombrar.");
        }
        if (rifa.getEstado() != EstadoRifa.BORRADOR && premios.contarVigentes(rifaId) <= 1) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "ULTIMO_PREMIO",
                "Una rifa " + rifa.getEstado().etiqueta() + " necesita al menos un premio.");
        }
        premio.retirar(clock.instant());
        auditoria.registrar("PREMIO_RETIRADO", ENTIDAD_PREMIO, premioId,
            Map.of("rifaId", rifaId, "nombre", premio.getNombre()));
        premios.flush();
        return detalleDe(rifa);
    }

    /** Cambia la imagen del premio, o la quita si {@code archivo} es {@code null} (RF-RIF-02). */
    @Transactional
    public DetalleRifa cambiarImagenPremio(Long rifaId, Long premioId, byte[] archivo, int versionEsperada) {
        byte[] imagen = archivo == null ? null : ImagenPremio.convertir(archivo);
        Rifa rifa = rifas.bloquear(rifaId).orElseThrow(RifasService::rifaNoEncontrada);
        verificarEditable(rifa);
        if (!premiosJdbc.guardarImagen(rifaId, premioId, imagen, versionEsperada)) {
            verificarVersion(premioDe(rifaId, premioId).getVersion(), versionEsperada);
        }
        auditoria.registrar(imagen == null ? "PREMIO_IMAGEN_RETIRADA" : "PREMIO_IMAGEN_CAMBIADA", ENTIDAD_PREMIO,
            premioId, Map.of("rifaId", rifaId));
        return detalleDe(rifa);
    }

    /**
     * Cambia el orden en que se muestran y se sortean los premios vigentes. {@code orden} los trae todos: si falta o
     * sobra alguno es porque otra persona los cambió.
     */
    @Transactional
    public DetalleRifa ordenarPremios(Long rifaId, List<Long> orden) {
        Rifa rifa = rifas.bloquear(rifaId).orElseThrow(RifasService::rifaNoEncontrada);
        verificarEditable(rifa);
        List<Long> actual = premios.idsVigentes(rifaId);
        Set<Long> pedidos = new HashSet<>(orden);
        if (orden.size() != actual.size() || !pedidos.equals(new HashSet<>(actual))) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CONFLICTO_EDICION",
                "Otro administrador modificó los premios; recargue.");
        }
        if (!orden.equals(actual)) {
            premiosJdbc.ordenar(rifaId, orden);
            auditoria.registrar("PREMIOS_ORDENADOS", ENTIDAD_RIFA, rifaId, Map.of("antes", actual, "despues", orden));
        }
        return detalleDe(rifa);
    }

    /**
     * Comprueba que se puedan entregar boletas de este premio: que exista en la rifa y no esté retirado.
     * Que la rifa esté ACTIVA lo comprueba la entrega al reservar los números (RN-RIF-03).
     */
    @Transactional(readOnly = true)
    public void verificarPremioEntregable(Long rifaId, Long premioId) {
        Premio premio = premios.findById(premioId).filter(p -> p.getRifaId().equals(rifaId))
            .orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND, "PREMIO_NO_ENCONTRADO",
                "El premio no existe en esta rifa."));
        if (premio.isRetirado()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PREMIO_RETIRADO",
                "El premio «" + premio.getNombre() + "» fue retirado; elija otro.");
        }
    }

    /** El sorteo solo se hace con la rifa CERRADA: ya no se entregan más boletas (RN-GAN-05). */
    @Transactional(readOnly = true)
    public void verificarCerradaParaSorteo(Long id) {
        verificarCerrada(obtener(id));
    }

    /** Como {@link #verificarCerradaParaSorteo}, y bloquea la rifa hasta el final de la transacción. */
    @Transactional
    public void bloquearParaSorteo(Long id) {
        verificarCerrada(rifas.bloquear(id).orElseThrow(RifasService::rifaNoEncontrada));
    }

    /** CERRADA → SORTEADA, cuando el módulo de sorteo registró el último ganador (RF-GAN-06). */
    @Transactional
    public void marcarSorteada(Long id) {
        Rifa rifa = obtener(id);
        verificarCerrada(rifa);
        rifa.cambiarEstado(EstadoRifa.SORTEADA, clock.instant());
        auditoria.registrar("RIFA_SORTEADA", ENTIDAD_RIFA, id, Map.of());
        rifas.flush();
    }

    // ───────────── apoyo ─────────────

    private static void verificarCerrada(Rifa rifa) {
        if (rifa.getEstado() != EstadoRifa.CERRADA) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RIFA_NO_CERRADA", rifa.getEstado() == EstadoRifa.ACTIVA
                ? "Para sortear, primero cierre la rifa: no se podrán entregar más boletas."
                : "Una rifa " + rifa.getEstado().etiqueta() + " no se puede sortear.");
        }
    }

    private List<ResumenRifa> resumir(List<Rifa> lista) {
        Map<Long, Long> conteos = lista.isEmpty() ? Map.of()
            : premios.contarVigentesPorRifa(lista.stream().map(Rifa::getId).toList()).stream()
                .collect(Collectors.toMap(fila -> (Long) fila[0], fila -> (Long) fila[1]));
        return lista.stream().map(r -> new ResumenRifa(r.getId(), r.getNombre(), r.getFechaSorteo(),
            r.getAutorizacion(), r.getEstado(), conteos.getOrDefault(r.getId(), 0L), r.getUltimoNumero())).toList();
    }

    private DetalleRifa detalleDe(Rifa rifa) {
        Set<Long> conImagen = premiosJdbc.conImagen(rifa.getId());
        List<VistaPremio> lista = premios.findByRifaIdOrderByOrdenAsc(rifa.getId()).stream()
            .map(p -> new VistaPremio(p.getId(), p.getOrden(), p.getNombre(), p.getDescripcion(), p.isRetirado(),
                conImagen.contains(p.getId()), p.getVersion()))
            .toList();
        List<EstadoRifa> transiciones = new ArrayList<>(rifa.getEstado().transicionesManuales());
        if (rifa.getEstado() == EstadoRifa.CERRADA && ganadores.tieneGanadores(rifa.getId())) {
            transiciones.remove(EstadoRifa.ACTIVA);
        }
        return new DetalleRifa(rifa.getId(), rifa.getNombre(), rifa.getDescripcion(), rifa.getFechaSorteo(),
            rifa.getAutorizacion(), rifa.getEstado(), rifa.getUltimoNumero(), rifa.tieneBoletas(), rifa.getCreadoEn(),
            rifa.getActualizadoEn(), rifa.getVersion(), lista, transiciones);
    }

    private static String accionDe(EstadoRifa desde, EstadoRifa hacia) {
        return switch (hacia) {
            case ACTIVA -> desde == EstadoRifa.CERRADA ? "RIFA_REABIERTA" : "RIFA_ACTIVADA";
            case CERRADA -> "RIFA_CERRADA";
            case CANCELADA -> "RIFA_CANCELADA";
            default -> "RIFA_ESTADO";
        };
    }

    private static Map<String, Object> valores(Rifa rifa) {
        Map<String, Object> valores = new LinkedHashMap<>();
        valores.put("nombre", rifa.getNombre());
        valores.put("descripcion", rifa.getDescripcion());
        valores.put("fechaSorteo", rifa.getFechaSorteo() == null ? null : rifa.getFechaSorteo().toString());
        valores.put("autorizacion", rifa.getAutorizacion());
        return valores;
    }

    private static Map<String, Object> valores(Premio premio) {
        Map<String, Object> valores = new LinkedHashMap<>();
        valores.put("nombre", premio.getNombre());
        valores.put("descripcion", premio.getDescripcion());
        return valores;
    }

    /** {@code {campos, antes: {...}, despues: {...}}} solo con los campos que cambiaron. */
    private static Map<String, Object> cambiosDe(List<String> campos, Map<String, Object> antes,
                                                 Map<String, Object> despues) {
        Function<Map<String, Object>, Map<String, Object>> filtrar = valores -> {
            Map<String, Object> filtrado = new LinkedHashMap<>();
            campos.forEach(campo -> filtrado.put(campo, valores.get(campo)));
            return filtrado;
        };
        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("campos", campos);
        detalle.put("antes", filtrar.apply(antes));
        detalle.put("despues", filtrar.apply(despues));
        return detalle;
    }

    private static DatosRifa validados(DatosRifa datos) {
        DatosRifa normalizados = datos.normalizar();
        Map<String, String> errores = normalizados.errores();
        if (!errores.isEmpty()) {
            throw ErrorNegocio.validacion(errores);
        }
        return normalizados;
    }

    private static DatosPremio validados(DatosPremio datos) {
        DatosPremio normalizados = datos.normalizar();
        Map<String, String> errores = normalizados.errores();
        if (!errores.isEmpty()) {
            throw ErrorNegocio.validacion(errores);
        }
        return normalizados;
    }

    private Rifa obtener(Long id) {
        return rifas.findById(id).orElseThrow(RifasService::rifaNoEncontrada);
    }

    private Premio premioDe(Long rifaId, Long premioId) {
        return premios.findById(premioId).filter(p -> p.getRifaId().equals(rifaId))
            .orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND, "PREMIO_NO_ENCONTRADO",
                "El premio no existe en esta rifa."));
    }

    private static void verificarEditable(Rifa rifa) {
        if (!rifa.getEstado().editable()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RIFA_NO_EDITABLE",
                "Una rifa " + rifa.getEstado().etiqueta() + " ya no se puede modificar.");
        }
    }

    private static void verificarVersion(int actual, int esperada) {
        if (actual != esperada) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CONFLICTO_EDICION",
                "Otro administrador modificó esta rifa; recargue.");
        }
    }

    private static ErrorNegocio rifaNoEncontrada() {
        return new ErrorNegocio(HttpStatus.NOT_FOUND, "RIFA_NO_ENCONTRADA", "La rifa no existe.");
    }
}
