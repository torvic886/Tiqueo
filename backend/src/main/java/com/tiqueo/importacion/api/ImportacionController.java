package com.tiqueo.importacion.api;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.tiqueo.importacion.ConsultaImportacion.Archivo;
import com.tiqueo.importacion.ConsultaImportacion.PaginaFilas;
import com.tiqueo.importacion.ConsultaImportacion.PaginaImportaciones;
import com.tiqueo.importacion.ConsultaImportacion.Resultado;
import com.tiqueo.importacion.ConsultaImportacion.VistaPrevia;
import com.tiqueo.importacion.ImportacionService;
import com.tiqueo.importacion.dominio.EstadoFila;

/** Importar clientes desde Excel: solo ADM (D-15). */
@RestController
@RequestMapping("/api/importaciones")
@PreAuthorize("hasRole('ADM')")
class ImportacionController {

    private static final MediaType XLSX =
        MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ImportacionService importacion;

    ImportacionController(ImportacionService importacion) {
        this.importacion = importacion;
    }

    /** {@code mapeo}: campo de Tiqueo → índice de la columna. */
    record Relacion(Map<String, Integer> mapeo) {
    }

    /** {@code excepciones}: números de fila con la decisión contraria a {@code actualizarTodas}. */
    record Decision(boolean actualizarTodas, List<Integer> excepciones) {
    }

    @PostMapping("/analizar")
    Archivo analizar(@RequestParam(required = false) MultipartFile archivo,
                     @RequestParam(required = false) String hoja) throws IOException {
        return archivo == null ? importacion.cargar(null, null, null)
            : importacion.cargar(archivo.getOriginalFilename(), archivo.getBytes(), hoja);
    }

    @PostMapping("/{token}/columnas")
    VistaPrevia clasificar(@PathVariable String token, @RequestBody Relacion cuerpo) {
        return importacion.clasificar(token, cuerpo.mapeo());
    }

    @GetMapping("/{token}/filas")
    PaginaFilas filas(@PathVariable String token, @RequestParam EstadoFila estado,
                      @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
        return importacion.filas(token, estado, pagina, tamano);
    }

    @PostMapping("/{token}/confirmar")
    Resultado confirmar(@PathVariable String token, @RequestBody Decision cuerpo) {
        return importacion.confirmar(token, cuerpo.actualizarTodas(),
            cuerpo.excepciones() == null ? Set.of() : Set.copyOf(cuerpo.excepciones()));
    }

    @GetMapping("/{token}/errores.xlsx")
    ResponseEntity<byte[]> errores(@PathVariable String token) {
        return ResponseEntity.ok().contentType(XLSX).cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("filas-con-error.xlsx").build().toString())
            .body(importacion.excelDeErrores(token));
    }

    @GetMapping
    PaginaImportaciones historial(@RequestParam(defaultValue = "0") int pagina,
                                  @RequestParam(defaultValue = "10") int tamano) {
        return importacion.historial(pagina, tamano);
    }
}
