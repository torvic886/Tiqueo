package com.tiqueo.sorteo;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import com.tiqueo.sorteo.ConsultaSorteo.EstadoSorteo;
import com.tiqueo.sorteo.ConsultaSorteo.EventoSorteo;
import com.tiqueo.sorteo.ConsultaSorteo.Ganador;
import com.tiqueo.sorteo.ConsultaSorteo.PremioSorteo;

/** Acta del sorteo en PDF (RF-GAN-07): rifa, ganadores y boletas devueltas o rechazadas. */
@Component
class ActaSorteoPdf {

    private static final ZoneId COLOMBIA = ZoneId.of("America/Bogota");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
        .withZone(COLOMBIA);

    private static final Color NOCHE = new Color(0x0f, 0x1b, 0x33);
    private static final Color GRIS = new Color(0x4a, 0x58, 0x73);
    private static final Color BORDE = new Color(0xd3, 0xdb, 0xe7);
    private static final Color FONDO = new Color(0xf4, 0xf6, 0xfa);

    private static final Font TITULO = new Font(Font.HELVETICA, 18, Font.BOLD, NOCHE);
    private static final Font SUBTITULO = new Font(Font.HELVETICA, 12, Font.BOLD, NOCHE);
    private static final Font TEXTO = new Font(Font.HELVETICA, 9.5f, Font.NORMAL, NOCHE);
    private static final Font NEGRITA = new Font(Font.HELVETICA, 9.5f, Font.BOLD, NOCHE);
    private static final Font MENOR = new Font(Font.HELVETICA, 8.5f, Font.NORMAL, GRIS);

    byte[] generar(EstadoSorteo s, Instant ahora) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document pdf = new Document(PageSize.LETTER, 48, 48, 48, 48);
        PdfWriter.getInstance(pdf, salida);
        pdf.addTitle("Acta del sorteo · " + s.rifa());
        pdf.open();

        pdf.add(new Paragraph("Acta del sorteo", TITULO));
        pdf.add(new Paragraph(s.rifa(), SUBTITULO));
        pdf.add(datos(s));

        pdf.add(seccion("Ganadores"));
        pdf.add(ganadores(s.premios()));
        if (s.premios().stream().anyMatch(p -> p.ganador() != null && !p.ganador().verificadoQr())) {
            pdf.add(new Paragraph("Número digitado: no se leyó el código QR, por lo que la firma de la boleta no se "
                + "comprobó; se confirmó a la vista.", MENOR));
        }

        List<EventoSorteo> descartadas = s.eventos().reversed().stream()
            .filter(e -> !"GANADOR_REGISTRADO".equals(e.accion())).toList();
        pdf.add(seccion("Boletas devueltas a la urna o rechazadas"));
        pdf.add(descartadas.isEmpty() ? new Paragraph("Ninguna.", TEXTO) : descartadas(descartadas));

        pdf.add(firmas());
        Paragraph pie = new Paragraph("Generada por Tiqueo el " + FECHA_HORA.format(ahora) + " (hora de Colombia).",
            MENOR);
        pie.setSpacingBefore(18);
        pdf.add(pie);
        pdf.close();
        return salida.toByteArray();
    }

    private static PdfPTable datos(EstadoSorteo s) {
        List<Instant> horas = s.premios().stream().filter(p -> p.ganador() != null).map(p -> p.ganador().creadoEn())
            .sorted().toList();
        PdfPTable tabla = tabla(1.4f, 3f);
        dato(tabla, "Fecha programada", FECHA.format(s.fechaSorteo()));
        dato(tabla, "Primer ganador registrado", FECHA_HORA.format(horas.getFirst()));
        dato(tabla, "Último ganador registrado", FECHA_HORA.format(horas.getLast()));
        if (s.autorizacion() != null) {
            dato(tabla, "Autorización", s.autorizacion());
        }
        dato(tabla, "Boletas participantes", String.valueOf(s.boletasEnUrna()));
        dato(tabla, "Boletas anuladas", String.valueOf(s.boletasAnuladas()));
        return tabla;
    }

    private static PdfPTable ganadores(List<PremioSorteo> premios) {
        PdfPTable tabla = tabla(2.2f, 1.1f, 2.6f, 1.5f, 2.2f);
        encabezado(tabla, "Premio", "Boleta", "Ganador", "Verificación", "Registro");
        for (PremioSorteo p : premios) {
            Ganador g = p.ganador();
            celda(tabla, p.orden() + ". " + p.nombre(), NEGRITA);
            if (g == null) {
                PdfPCell vacia = new PdfPCell(new Phrase("Sin ganador: el premio no tenía boletas vigentes.", TEXTO));
                vacia.setColspan(4);
                estilo(vacia);
                tabla.addCell(vacia);
                continue;
            }
            celda(tabla, numero(g.numero()) + (g.copia() > 1 ? "\nCopia " + g.copia() : ""), NEGRITA);
            celda(tabla, g.cliente() + "\nC.C. " + g.cedula(), TEXTO);
            celda(tabla, g.verificadoQr() ? "Firma del QR" : "Número digitado", TEXTO);
            celda(tabla, FECHA_HORA.format(g.creadoEn()) + "\n" + g.usuario(), TEXTO);
        }
        return tabla;
    }

    private static PdfPTable descartadas(List<EventoSorteo> eventos) {
        PdfPTable tabla = tabla(1.8f, 1.1f, 2.4f, 1.6f, 1.9f);
        encabezado(tabla, "Fecha y hora", "Boleta", "Premio que se sorteaba", "Resultado", "Motivo");
        for (EventoSorteo e : eventos) {
            celda(tabla, FECHA_HORA.format(e.ocurridoEn()), TEXTO);
            celda(tabla, e.numero() == null ? "—" : numero(e.numero()), TEXTO);
            celda(tabla, e.premio(), TEXTO);
            celda(tabla, "SORTEO_BOLETA_DEVUELTA".equals(e.accion()) ? "Devuelta a la urna" : "Rechazada", TEXTO);
            celda(tabla, e.motivo(), TEXTO);
        }
        return tabla;
    }

    private static PdfPTable firmas() {
        PdfPTable tabla = tabla(1f, 1f);
        tabla.setSpacingBefore(56);
        tabla.setKeepTogether(true);
        for (String texto : List.of("Responsable del sorteo", "Testigo")) {
            PdfPCell celda = new PdfPCell(new Phrase("______________________________\n" + texto + "\nNombre y C.C.:",
                TEXTO));
            celda.setBorder(Rectangle.NO_BORDER);
            celda.setLeading(0, 1.5f);
            tabla.addCell(celda);
        }
        return tabla;
    }

    private static Paragraph seccion(String texto) {
        Paragraph p = new Paragraph(texto, SUBTITULO);
        p.setSpacingBefore(16);
        p.setSpacingAfter(2);
        p.setKeepTogether(true);
        return p;
    }

    private static PdfPTable tabla(float... anchos) {
        PdfPTable tabla = new PdfPTable(anchos);
        tabla.setWidthPercentage(100);
        tabla.setSpacingBefore(8);
        return tabla;
    }

    private static void encabezado(PdfPTable tabla, String... textos) {
        for (String t : textos) {
            PdfPCell c = new PdfPCell(new Phrase(t, NEGRITA));
            estilo(c);
            c.setBackgroundColor(FONDO);
            tabla.addCell(c);
        }
        tabla.setHeaderRows(1);
    }

    private static void dato(PdfPTable tabla, String nombre, String valor) {
        celda(tabla, nombre, MENOR);
        celda(tabla, valor, TEXTO);
    }

    private static void celda(PdfPTable tabla, String texto, Font fuente) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fuente));
        estilo(c);
        tabla.addCell(c);
    }

    private static void estilo(PdfPCell c) {
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(BORDE);
        c.setPadding(6);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
    }

    private static String numero(long numero) {
        return "%06d".formatted(numero);
    }
}
