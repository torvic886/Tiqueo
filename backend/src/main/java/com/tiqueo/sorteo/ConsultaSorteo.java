package com.tiqueo.sorteo;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.tiqueo.sorteo.dominio.Motivo;

/** Tipos de lectura del sorteo (RF-GAN). */
public final class ConsultaSorteo {

    private ConsultaSorteo() {
    }

    /** Datos de una boleta existente. {@code copiaVigente} es la única copia válida (RN-PRN-03). */
    public record BoletaRevisada(long id, long numero, long rifaId, String rifa, long premioId, String premio,
                                 long clienteId, String cedula, String cliente, String telefono, boolean anulada,
                                 int copiaVigente, Instant entregadaEn, boolean ganadora) {
    }

    /**
     * Resultado de revisar una boleta.
     *
     * @param conQr  {@code false} si se digitó el número: la firma no se pudo comprobar
     * @param numero número leído; {@code null} si el código no es de Tiqueo
     * @param copia  copia leída del QR; {@code null} si se digitó el número
     * @param boleta {@code null} si el código es falso o la boleta no existe: no se muestran datos
     */
    public record Revision(Motivo motivo, String mensaje, boolean conQr, Long numero, Integer copia,
                           BoletaRevisada boleta) {
    }

    public record Ganador(long numero, String cedula, String cliente, String telefono, int copia,
                          boolean verificadoQr, String usuario, Instant creadoEn) {
    }

    /** {@code boletas} son las vigentes de ese premio; con 0, el premio no se puede sortear. */
    public record PremioSorteo(long id, int orden, String nombre, long boletas, Ganador ganador) {
    }

    /** Lo ocurrido durante el sorteo, del más reciente al más antiguo. */
    public record EventoSorteo(Instant ocurridoEn, String accion, Long numero, String premio, String motivo,
                               boolean conQr, String usuario) {
    }

    public record EstadoSorteo(long rifaId, String rifa, String estado, LocalDate fechaSorteo, String autorizacion,
                               long boletasEnUrna, long boletasAnuladas, List<PremioSorteo> premios,
                               List<EventoSorteo> eventos) {
    }
}
