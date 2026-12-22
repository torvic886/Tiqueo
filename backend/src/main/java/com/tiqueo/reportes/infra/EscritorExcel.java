package com.tiqueo.reportes.infra;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

import com.tiqueo.compartido.TiempoConfig;
import com.tiqueo.reportes.dominio.Columna;

/** Libro de Excel con título, filtros aplicados y tabla con autofiltro. Los textos nunca se vuelven fórmulas. */
public class EscritorExcel implements Escritor {

    private static final int FILA_TITULOS = 3;

    private final SXSSFWorkbook libro = new SXSSFWorkbook(100);
    private final SXSSFSheet hoja;
    private final List<Columna> columnas;
    private final CellStyle[] estilos;
    private int siguiente = FILA_TITULOS + 1;

    public EscritorExcel(String titulo, String filtros, List<Columna> columnas) {
        this.columnas = columnas;
        this.hoja = libro.createSheet("Reporte");
        CellStyle negrita = libro.createCellStyle();
        Font fuente = libro.createFont();
        fuente.setBold(true);
        negrita.setFont(fuente);
        Cell celdaTitulo = hoja.createRow(0).createCell(0);
        celdaTitulo.setCellValue(titulo);
        celdaTitulo.setCellStyle(negrita);
        hoja.createRow(1).createCell(0).setCellValue(filtros);

        Row titulos = hoja.createRow(FILA_TITULOS);
        estilos = new CellStyle[columnas.size()];
        for (int i = 0; i < columnas.size(); i++) {
            Columna c = columnas.get(i);
            Cell celda = titulos.createCell(i);
            celda.setCellValue(c.titulo());
            celda.setCellStyle(negrita);
            hoja.setColumnWidth(i, (c.ancho() + 3) * 256);
            estilos[i] = estilo(c.tipo());
        }
        hoja.createFreezePane(0, FILA_TITULOS + 1);
    }

    @Override
    public void fila(Object[] valores) {
        Row fila = hoja.createRow(siguiente++);
        for (int i = 0; i < valores.length; i++) {
            if (valores[i] == null) {
                continue;
            }
            Cell celda = fila.createCell(i);
            switch (valores[i]) {
                case Long n -> celda.setCellValue(n);
                case LocalDate dia -> celda.setCellValue(dia);
                case Instant momento -> celda.setCellValue(LocalDateTime.ofInstant(momento, TiempoConfig.ZONA_COLOMBIA));
                default -> celda.setCellValue(valores[i].toString());
            }
            if (estilos[i] != null) {
                celda.setCellStyle(estilos[i]);
            }
        }
    }

    @Override
    public byte[] terminar() {
        if (siguiente == FILA_TITULOS + 1) {
            hoja.createRow(siguiente).createCell(0).setCellValue("No hay datos con estos filtros.");
        } else {
            hoja.setAutoFilter(new CellRangeAddress(FILA_TITULOS, siguiente - 1, 0, columnas.size() - 1));
        }
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Borra también el archivo temporal de POI. */
    @Override
    public void close() {
        try {
            libro.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private CellStyle estilo(Columna.Tipo tipo) {
        String formato = switch (tipo) {
            case TEXTO -> null;
            case CANTIDAD -> "#,##0";
            case BOLETA -> "000000";
            case FECHA -> "dd/mm/yyyy";
            case FECHA_HORA -> "dd/mm/yyyy hh:mm";
        };
        if (formato == null) {
            return null;
        }
        CellStyle estilo = libro.createCellStyle();
        estilo.setDataFormat(libro.createDataFormat().getFormat(formato));
        return estilo;
    }
}
