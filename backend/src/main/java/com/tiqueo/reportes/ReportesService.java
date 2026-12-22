package com.tiqueo.reportes;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.TiempoConfig;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.reportes.ResumenReportes.Agrupacion;
import com.tiqueo.reportes.ResumenReportes.Punto;
import com.tiqueo.reportes.dominio.Filtros;
import com.tiqueo.reportes.dominio.Formato;
import com.tiqueo.reportes.dominio.TipoReporte;
import com.tiqueo.reportes.infra.Escritor;
import com.tiqueo.reportes.infra.EscritorExcel;
import com.tiqueo.reportes.infra.EscritorPdf;
import com.tiqueo.reportes.infra.ReportesJdbc;

/** Indicadores y reportes (RF-REP). El OPE solo ve los de las boletas que él entregó (RF-REP-09). */
@Service
public class ReportesService {

    /** Con más días, el gráfico pasa a meses para que las barras se distingan. */
    private static final int MAXIMO_DIAS = 62;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ReportesJdbc reportes;
    private final Clock reloj;

    ReportesService(ReportesJdbc reportes, Clock reloj) {
        this.reportes = reportes;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public ResumenReportes resumen(Filtros solicitados) {
        Filtros filtros = preparar(solicitados);
        Instant hoy = LocalDate.ofInstant(reloj.instant(), TiempoConfig.ZONA_COLOMBIA)
            .atStartOfDay(TiempoConfig.ZONA_COLOMBIA).toInstant();
        List<Punto> dias = reportes.porDia(filtros);
        boolean porMes = !dias.isEmpty()
            && ChronoUnit.DAYS.between(dias.getFirst().fecha(), dias.getLast().fecha()) >= MAXIMO_DIAS;
        return new ResumenReportes(reportes.indicadores(filtros, hoy), porMes ? Agrupacion.MES : Agrupacion.DIA,
            completar(dias, porMes));
    }

    @Transactional(readOnly = true)
    public byte[] generar(TipoReporte tipo, Formato formato, Filtros solicitados) {
        if (tipo.soloAdministrador() && !SesionActual.esAdministrador()) {
            throw new AccessDeniedException("Reporte solo para administradores");
        }
        Filtros filtros = preparar(solicitados);
        String descripcion = describir(tipo, filtros);
        try (Escritor escritor = switch (formato) {
            case XLSX -> new EscritorExcel(tipo.titulo(), descripcion, tipo.columnas());
            case PDF -> new EscritorPdf(tipo.titulo(), descripcion, tipo.columnas(), reloj.instant());
        }) {
            int maximo = formato.maximoFilas();
            int[] filas = {0};
            // Se pide una fila de más: si llega, el reporte no cabe y se avisa en lugar de entregarlo cortado.
            reportes.recorrer(tipo, filtros, maximo + 1, valores -> {
                if (++filas[0] > maximo) {
                    throw demasiadasFilas(formato);
                }
                escritor.fila(valores);
            });
            return escritor.terminar();
        }
    }

    private String describir(TipoReporte tipo, Filtros f) {
        List<String> partes = new ArrayList<>();
        if (tipo != TipoReporte.IMPORTACIONES) {
            partes.add("Rifa: " + (f.rifaId() == null ? "todas" : reportes.nombre("rifa", f.rifaId())));
            if (f.premioId() != null) {
                partes.add("Premio: " + reportes.nombre("premio", f.premioId()));
            }
            if (f.usuarioId() != null) {
                partes.add("Entregadas por: " + reportes.nombre("usuario", f.usuarioId()));
            }
            if (f.cedula() != null) {
                partes.add("Cédula: " + f.cedula());
            }
        }
        if (f.desde() != null && f.hasta() != null) {
            partes.add("Fechas: " + FECHA.format(f.desde()) + " a " + FECHA.format(f.hasta()));
        } else if (f.desde() != null) {
            partes.add("Desde: " + FECHA.format(f.desde()));
        } else if (f.hasta() != null) {
            partes.add("Hasta: " + FECHA.format(f.hasta()));
        } else {
            partes.add("Fechas: todas");
        }
        return String.join(" · ", partes);
    }

    /** Agrega los días o meses sin entregas, para que el gráfico no los esconda. */
    private static List<Punto> completar(List<Punto> dias, boolean porMes) {
        if (dias.isEmpty()) {
            return dias;
        }
        Map<LocalDate, Long> sumas = new TreeMap<>();
        LocalDate ultimo = dias.getLast().fecha();
        LocalDate fecha = porMes ? YearMonth.from(dias.getFirst().fecha()).atDay(1) : dias.getFirst().fecha();
        while (!fecha.isAfter(ultimo)) {
            sumas.put(fecha, 0L);
            fecha = porMes ? fecha.plusMonths(1) : fecha.plusDays(1);
        }
        for (Punto p : dias) {
            sumas.merge(porMes ? YearMonth.from(p.fecha()).atDay(1) : p.fecha(), p.boletas(), Long::sum);
        }
        return sumas.entrySet().stream().map(e -> new Punto(e.getKey(), e.getValue())).toList();
    }

    private static Filtros preparar(Filtros f) {
        String cedula = f.cedula() == null ? "" : f.cedula().replaceAll("\\D", "");
        if (f.desde() != null && f.hasta() != null && f.desde().isAfter(f.hasta())) {
            throw ErrorNegocio.validacion(Map.of("desde", "La fecha inicial es posterior a la final."));
        }
        Long usuario = SesionActual.esAdministrador() ? f.usuarioId() : SesionActual.usuarioIdObligatorio();
        return new Filtros(f.rifaId(), f.premioId(), usuario, cedula.isEmpty() ? null : cedula, f.desde(), f.hasta());
    }

    private static ErrorNegocio demasiadasFilas(Formato formato) {
        String maximo = String.format(Locale.of("es", "CO"), "%,d", formato.maximoFilas());
        return new ErrorNegocio(HttpStatus.CONFLICT, "REPORTE_MUY_GRANDE", formato == Formato.PDF
            ? "El PDF admite hasta " + maximo + " filas. Descárguelo en Excel o use más filtros."
            : "El reporte supera " + maximo + " filas. Use más filtros, por ejemplo una rifa o un rango de fechas.");
    }
}
