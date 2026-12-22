package com.tiqueo.reportes.infra;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;

import com.tiqueo.compartido.TiempoConfig;
import com.tiqueo.reportes.dominio.Columna;

/** Tabla en carta horizontal; los títulos se repiten en cada página y el pie lleva la fecha y el número. */
public class EscritorPdf implements Escritor {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        .withZone(TiempoConfig.ZONA_COLOMBIA);
    private static final Locale ESPANOL = Locale.of("es", "CO");
    private static final int FILAS_POR_BLOQUE = 200;

    private static final Color NOCHE = new Color(0x0f, 0x1b, 0x33);
    private static final Color GRIS = new Color(0x4a, 0x58, 0x73);
    private static final Color BORDE = new Color(0xd3, 0xdb, 0xe7);
    private static final Color FONDO = new Color(0xf4, 0xf6, 0xfa);
    private static final Font TITULO = new Font(Font.HELVETICA, 16, Font.BOLD, NOCHE);
    private static final Font TEXTO = new Font(Font.HELVETICA, 8.5f, Font.NORMAL, NOCHE);
    private static final Font NEGRITA = new Font(Font.HELVETICA, 8.5f, Font.BOLD, NOCHE);
    private static final Font MENOR = new Font(Font.HELVETICA, 8.5f, Font.NORMAL, GRIS);

    private final ByteArrayOutputStream salida = new ByteArrayOutputStream();
    private final Document pdf = new Document(PageSize.LETTER.rotate(), 36, 36, 36, 46);
    private final List<Columna> columnas;
    private final PdfPTable tabla;
    private int filas;

    public EscritorPdf(String titulo, String filtros, List<Columna> columnas, Instant ahora) {
        this.columnas = columnas;
        PdfWriter escritor = PdfWriter.getInstance(pdf, salida);
        escritor.setPageEvent(new Pie("Generado por Tiqueo el " + FECHA_HORA.format(ahora) + " (hora de Colombia)"));
        pdf.addTitle(titulo);
        pdf.open();
        pdf.add(new Paragraph(titulo, TITULO));
        pdf.add(new Paragraph(filtros, MENOR));

        float[] anchos = new float[columnas.size()];
        for (int i = 0; i < anchos.length; i++) {
            anchos[i] = columnas.get(i).ancho();
        }
        tabla = new PdfPTable(anchos);
        tabla.setWidthPercentage(100);
        tabla.setSpacingBefore(10);
        for (Columna c : columnas) {
            PdfPCell celda = celda(c.titulo(), NEGRITA, c.tipo());
            celda.setBackgroundColor(FONDO);
            tabla.addCell(celda);
        }
        tabla.setHeaderRows(1);
        // Se entrega al documento por bloques para no guardar todas las celdas en memoria.
        tabla.setComplete(false);
    }

    @Override
    public void fila(Object[] valores) {
        for (int i = 0; i < valores.length; i++) {
            Columna.Tipo tipo = columnas.get(i).tipo();
            tabla.addCell(celda(texto(valores[i], tipo), TEXTO, tipo));
        }
        if (++filas % FILAS_POR_BLOQUE == 0) {
            pdf.add(tabla);
        }
    }

    @Override
    public byte[] terminar() {
        tabla.setComplete(true);
        pdf.add(tabla);
        if (filas == 0) {
            pdf.add(new Paragraph("No hay datos con estos filtros.", TEXTO));
        }
        pdf.close();
        return salida.toByteArray();
    }

    @Override
    public void close() {
        // Todo está en memoria: no hay nada que liberar, aunque el reporte se interrumpa.
    }

    private static String texto(Object valor, Columna.Tipo tipo) {
        return switch (valor) {
            case null -> "—";
            case Long n when tipo == Columna.Tipo.BOLETA -> "%06d".formatted(n);
            case Long n -> String.format(ESPANOL, "%,d", n);
            case LocalDate dia -> FECHA.format(dia);
            case Instant momento -> FECHA_HORA.format(momento);
            default -> valor.toString();
        };
    }

    private static PdfPCell celda(String texto, Font fuente, Columna.Tipo tipo) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fuente));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(BORDE);
        c.setPadding(4);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        if (tipo == Columna.Tipo.CANTIDAD) {
            c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        }
        return c;
    }

    private static final class Pie extends PdfPageEventHelper {

        private final String texto;

        Pie(String texto) {
            this.texto = texto;
        }

        @Override
        public void onEndPage(PdfWriter escritor, Document documento) {
            ColumnText.showTextAligned(escritor.getDirectContent(), Element.ALIGN_LEFT, new Phrase(texto, MENOR),
                documento.left(), 26, 0);
            ColumnText.showTextAligned(escritor.getDirectContent(), Element.ALIGN_RIGHT,
                new Phrase("Página " + escritor.getPageNumber(), MENOR), documento.right(), 26, 0);
        }
    }
}
