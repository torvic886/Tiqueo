package com.tiqueo.reportes.api;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.compartido.TiempoConfig;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.reportes.ReportesService;
import com.tiqueo.reportes.ResumenReportes;
import com.tiqueo.reportes.dominio.Filtros;
import com.tiqueo.reportes.dominio.Formato;
import com.tiqueo.reportes.dominio.TipoReporte;

/** Reportes (RF-REP). El servicio limita al OPE a lo que él entregó. */
@RestController
@RequestMapping("/api/reportes")
class ReportesController {

    private static final MediaType EXCEL =
        MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportesService reportes;
    private final Clock reloj;

    ReportesController(ReportesService reportes, Clock reloj) {
        this.reportes = reportes;
        this.reloj = reloj;
    }

    /** Parámetros comunes de la consulta. */
    record Parametros(Long rifa, Long premio, Long usuario, String cedula,
                      @DateTimeFormat(iso = ISO.DATE) LocalDate desde,
                      @DateTimeFormat(iso = ISO.DATE) LocalDate hasta) {

        Filtros filtros() {
            return new Filtros(rifa, premio, usuario, cedula, desde, hasta);
        }
    }

    @GetMapping("/resumen")
    ResumenReportes resumen(Parametros parametros) {
        return reportes.resumen(parametros.filtros());
    }

    @GetMapping("/{tipo}")
    ResponseEntity<byte[]> descargar(@PathVariable String tipo, @RequestParam String formato, Parametros parametros) {
        TipoReporte reporte = TipoReporte.deRuta(tipo).orElseThrow(ReportesController::noExiste);
        Formato salida = Arrays.stream(Formato.values()).filter(f -> f.name().equalsIgnoreCase(formato)).findFirst()
            .orElseThrow(ReportesController::noExiste);
        byte[] archivo = reportes.generar(reporte, salida, parametros.filtros());
        String nombre = reporte.ruta() + "-" + LocalDate.ofInstant(reloj.instant(), TiempoConfig.ZONA_COLOMBIA) + "."
            + salida.name().toLowerCase(java.util.Locale.ROOT);
        return ResponseEntity.ok().contentType(salida == Formato.PDF ? MediaType.APPLICATION_PDF : EXCEL)
            .cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(nombre).build().toString())
            .body(archivo);
    }

    private static ErrorNegocio noExiste() {
        return new ErrorNegocio(HttpStatus.NOT_FOUND, "NO_ENCONTRADO", "El reporte no existe.");
    }
}
