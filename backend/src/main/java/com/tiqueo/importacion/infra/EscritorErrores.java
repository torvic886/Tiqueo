package com.tiqueo.importacion.infra;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;

import com.tiqueo.importacion.dominio.FilaRevisada;

/** Excel con las filas que no se importaron: las columnas originales más la fila y el motivo (RF-IMP-05). */
@Component
public class EscritorErrores {

    private static final int ANCHO = 20 * 256;
    private static final int ANCHO_MOTIVO = 50 * 256;

    /** Todo se escribe como texto: nada de lo que traía el archivo se convierte en fórmula. */
    public byte[] escribir(List<String> titulos, List<FilaRevisada> filas) {
        try (SXSSFWorkbook libro = new SXSSFWorkbook(100); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            SXSSFSheet hoja = libro.createSheet("Filas con error");
            CellStyle negrita = libro.createCellStyle();
            Font fuente = libro.createFont();
            fuente.setBold(true);
            negrita.setFont(fuente);

            Row encabezado = hoja.createRow(0);
            int motivo = titulos.size();
            for (int i = 0; i < titulos.size(); i++) {
                encabezado.createCell(i).setCellValue(titulos.get(i));
                hoja.setColumnWidth(i, ANCHO);
            }
            encabezado.createCell(motivo).setCellValue("Motivo del error");
            encabezado.createCell(motivo + 1).setCellValue("Fila en el archivo original");
            encabezado.forEach(celda -> celda.setCellStyle(negrita));
            hoja.setColumnWidth(motivo, ANCHO_MOTIVO);
            hoja.setColumnWidth(motivo + 1, ANCHO);
            hoja.createFreezePane(0, 1);

            int numero = 1;
            for (FilaRevisada fila : filas) {
                Row destino = hoja.createRow(numero++);
                for (int i = 0; i < titulos.size(); i++) {
                    String valor = fila.original().celda(i);
                    if (!valor.isEmpty()) {
                        destino.createCell(i).setCellValue(valor);
                    }
                }
                destino.createCell(motivo).setCellValue(fila.motivo());
                destino.createCell(motivo + 1).setCellValue(fila.original().numero());
            }
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
