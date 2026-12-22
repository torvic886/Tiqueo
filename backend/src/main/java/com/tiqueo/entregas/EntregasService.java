package com.tiqueo.entregas;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.clientes.ClientesService;
import com.tiqueo.clientes.ConsultaClientes.Ficha;
import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.entregas.infra.EntregasJdbc;
import com.tiqueo.entregas.infra.EntregasJdbc.FilaBoleta;
import com.tiqueo.entregas.infra.EntregasJdbc.FilaEntrega;
import com.tiqueo.firma.FirmaService;
import com.tiqueo.firma.dominio.CodigoQr;
import com.tiqueo.impresion.ImpresionService;
import com.tiqueo.impresion.ImpresionService.EstadoImpresion;
import com.tiqueo.impresion.ImpresionService.UltimoTrabajo;
import com.tiqueo.rifas.RifasService;

/**
 * Entrega de boletas: la operación central de Tiqueo (RF-GEN-07, RN-NUM, 03_MODELO_DATOS §4.1).
 * En una sola transacción reserva el bloque de números, registra la entrega y sus boletas firmadas y encola su
 * impresión. Si algo falla no queda ningún número asignado.
 */
@Service
public class EntregasService {

    /** Tope de seguridad por entrega. La pantalla pide confirmar desde 21 boletas (RF-GEN-06). */
    public static final int MAXIMO_POR_ENTREGA = 1000;

    private static final ZoneId COLOMBIA = ZoneId.of("America/Bogota");

    private final EntregasJdbc entregas;
    private final ClientesService clientes;
    private final RifasService rifas;
    private final FirmaService firma;
    private final ImpresionService impresion;
    private final AuditoriaService auditoria;
    private final Clock clock;

    EntregasService(EntregasJdbc entregas, ClientesService clientes, RifasService rifas, FirmaService firma,
                    ImpresionService impresion, AuditoriaService auditoria, Clock clock) {
        this.entregas = entregas;
        this.clientes = clientes;
        this.rifas = rifas;
        this.firma = firma;
        this.impresion = impresion;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** {@code trabajoId} y {@code errorImpresion} son del trabajo de impresión más reciente. */
    public record BoletaEntregada(long id, long numero, String estado, int copia, EstadoImpresion impresion,
                                  Long trabajoId, String errorImpresion, String qr) {
    }

    public record DetalleEntrega(long id, long rifaId, String rifa, long premioId, String premio, long clienteId,
                                 String cedula, String cliente, String usuario, int cantidad, long numeroDesde,
                                 long numeroHasta, Instant creadoEn, List<BoletaEntregada> boletas) {
    }

    /** Entrega en la lista de "últimas entregas": sin el detalle de cada boleta. */
    public record ResumenEntrega(long id, String premio, String cedula, String cliente, String usuario, int cantidad,
                                 long numeroDesde, long numeroHasta, Instant creadoEn, int impresas, int fallidas) {
    }

    public record Conteo(long enRifa, long total) {
    }

    @Transactional
    public DetalleEntrega entregar(long rifaId, long premioId, long clienteId, int cantidad) {
        if (cantidad < 1 || cantidad > MAXIMO_POR_ENTREGA) {
            throw ErrorNegocio.validacion(Map.of("cantidad",
                "La cantidad debe estar entre 1 y " + MAXIMO_POR_ENTREGA + "."));
        }
        Ficha cliente = clientes.ficha(clienteId);
        if (!cliente.activo()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CLIENTE_INACTIVO",
                "El cliente está inactivo. Actívelo para entregarle boletas.");
        }
        if (cliente.autorizaDatosEn() == null) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CLIENTE_SIN_AUTORIZACION",
                "Falta la autorización de tratamiento de datos del cliente.");
        }
        rifas.verificarPremioEntregable(rifaId, premioId);
        long claveId = firma.claveActiva();
        long usuarioId = SesionActual.usuarioIdObligatorio();

        long hasta = entregas.reservarNumeros(rifaId, cantidad).orElseThrow(() -> new ErrorNegocio(
            HttpStatus.CONFLICT, "RIFA_NO_ACTIVA", "La rifa no está activa: no se asignó ningún número."));
        long desde = hasta - cantidad + 1;
        long entregaId = entregas.insertarEntrega(rifaId, premioId, clienteId, usuarioId, cantidad, desde, hasta);
        entregas.insertarBoletas(entregaId, rifaId, premioId, clienteId, desde, hasta, claveId);
        impresion.encolarEntrega(entregaId, usuarioId);

        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("rifaId", rifaId);
        detalle.put("premioId", premioId);
        detalle.put("clienteId", clienteId);
        detalle.put("cantidad", cantidad);
        detalle.put("desde", desde);
        detalle.put("hasta", hasta);
        auditoria.registrar("ENTREGA_CREADA", "ENTREGA", entregaId, detalle);
        return detalle(entregaId);
    }

    /** Una entrega con sus boletas, su QR y su estado de impresión. El OPE solo ve las suyas (04_ARQUITECTURA §4). */
    @Transactional(readOnly = true)
    public DetalleEntrega detalle(long id) {
        FilaEntrega fila = entregas.entrega(id).filter(EntregasService::visible)
            .orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND, "ENTREGA_NO_ENCONTRADA", "La entrega no existe."));
        List<FilaBoleta> boletas = entregas.boletas(id);
        Map<Long, UltimoTrabajo> trabajos = impresion.ultimos(boletas.stream().map(FilaBoleta::id).toList());
        String nombreQr = CodigoQr.nombreParaQr(fila.nombres(), fila.apellidos());
        List<BoletaEntregada> lista = boletas.stream()
            .map(b -> {
                UltimoTrabajo t = trabajos.get(b.id());
                return new BoletaEntregada(b.id(), b.numero(), b.estado(), b.copia(), t == null ? null : t.estado(),
                    t == null ? null : t.id(), t == null ? null : t.error(),
                    firma.codigo(new CodigoQr(fila.rifaId(), b.numero(), fila.cedula(), nombreQr, b.copia(),
                        b.claveFirmaId())));
            })
            .toList();
        return new DetalleEntrega(fila.id(), fila.rifaId(), fila.rifa(), fila.premioId(), fila.premio(),
            fila.clienteId(), fila.cedula(), fila.nombres() + " " + fila.apellidos(), fila.usuario(), fila.cantidad(),
            fila.desde(), fila.hasta(), fila.creadoEn(), lista);
    }

    /** Entregas de hoy en la rifa (RF-GEN-10). El OPE ve solo las suyas; el ADM, todas. */
    @Transactional(readOnly = true)
    public List<ResumenEntrega> deHoy(long rifaId, int limite) {
        Instant inicio = EntregasJdbc.inicioDelDia(LocalDate.now(clock.withZone(COLOMBIA)));
        Long soloUsuario = SesionActual.esAdministrador() ? null : SesionActual.usuarioIdObligatorio();
        List<FilaEntrega> filas = entregas.delDia(rifaId, inicio, soloUsuario, Math.clamp(limite, 1, 50));
        return filas.stream().map(f -> {
            List<Long> ids = entregas.boletas(f.id()).stream().map(FilaBoleta::id).toList();
            Map<Long, EstadoImpresion> estados = impresion.estados(ids);
            int impresas = (int) estados.values().stream().filter(e -> e == EstadoImpresion.IMPRESO).count();
            int fallidas = (int) estados.values().stream().filter(e -> e == EstadoImpresion.FALLIDO).count();
            return new ResumenEntrega(f.id(), f.premio(), f.cedula(), f.nombres() + " " + f.apellidos(), f.usuario(),
                f.cantidad(), f.desde(), f.hasta(), f.creadoEn(), impresas, fallidas);
        }).toList();
    }

    /** Boletas vigentes del cliente en la rifa y en total (D-22). */
    @Transactional(readOnly = true)
    public Conteo conteo(long clienteId, long rifaId) {
        long[] valores = entregas.conteo(clienteId, rifaId);
        return new Conteo(valores[0], valores[1]);
    }

    private static boolean visible(FilaEntrega fila) {
        return SesionActual.esAdministrador() || fila.usuarioId() == SesionActual.usuarioIdObligatorio();
    }
}
