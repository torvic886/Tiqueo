package com.tiqueo.importacion.infra;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.ParserConfigurationException;

import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.openxml4j.exceptions.OpenXML4JException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.importacion.dominio.FilaExcel;

/**
 * Lee una hoja de un archivo .xlsx o .xls como texto (RNF-12):
 * <ul>
 *   <li>Los .xlsx se leen por partes, sin cargar el libro completo en memoria.</li>
 *   <li>Las fórmulas no se ejecutan: se toma el último resultado que guardó Excel.</li>
 *   <li>Se rechazan los archivos comprimidos que crecen de forma anormal, los dañados y los que tienen clave.</li>
 *   <li>Los números se leen completos, no como se ven: 1,09877E+09 llega como 1098765432.</li>
 * </ul>
 */
@Component
public class LectorExcel {

    private static final Logger LOG = LoggerFactory.getLogger(LectorExcel.class);
    private static final int COLUMNAS_MAXIMAS = 50;
    private static final int TEXTO_MAXIMO = 300;
    private static final int CIFRAS_MAXIMAS = 40;

    static {
        // Tamaño máximo de cada parte del archivo ya descomprimida.
        ZipSecureFile.setMaxEntrySize(200L * 1024 * 1024);
    }

    /** Hoja leída, sin las filas vacías. {@code hojas}: todas las del libro, para poder elegir otra. */
    public record Hoja(List<String> hojas, String nombre, List<FilaExcel> filas) {
    }

    /** @param hoja nombre de la hoja, o {@code null} para la primera que tenga datos */
    public Hoja leer(byte[] contenido, String hoja, int filasMaximas) {
        Path temporal = null;
        try {
            temporal = Files.createTempFile("tiqueo-importacion-", ".tmp");
            Files.write(temporal, contenido);
            return switch (FileMagic.valueOf(temporal.toFile())) {
                case OOXML -> leerXlsx(temporal, hoja, filasMaximas);
                case OLE2 -> leerXls(temporal, hoja, filasMaximas);
                default -> throw invalido();
            };
        } catch (ErrorNegocio e) {
            throw e;
        } catch (EncryptedDocumentException e) {
            throw conClave();
        } catch (IOException | OpenXML4JException | SAXException | ParserConfigurationException | RuntimeException e) {
            LOG.info("Excel rechazado: {}", e.toString());
            throw invalido();
        } finally {
            borrar(temporal);
        }
    }

    public static String letra(int columna) {
        return CellReference.convertNumToColString(columna);
    }

    // ───────────── .xlsx ─────────────

    private static Hoja leerXlsx(Path archivo, String pedida, int filasMaximas)
            throws IOException, OpenXML4JException, SAXException, ParserConfigurationException {
        try (OPCPackage paquete = OPCPackage.open(archivo.toFile(), PackageAccess.READ)) {
            ReadOnlySharedStringsTable textos = new ReadOnlySharedStringsTable(paquete, false);
            XSSFReader libro = new XSSFReader(paquete);
            List<String> hojas = new ArrayList<>();
            String nombre = null;
            List<FilaExcel> filas = List.of();
            XSSFReader.SheetIterator partes = (XSSFReader.SheetIterator) libro.getSheetsData();
            while (partes.hasNext()) {
                try (InputStream parte = partes.next()) {
                    String actual = partes.getSheetName();
                    hojas.add(actual);
                    if (pedida == null ? filas.isEmpty() : pedida.equals(actual)) {
                        Lectura lectura = new Lectura(filasMaximas);
                        XMLReader xml = XMLHelper.newXMLReader();
                        xml.setContentHandler(new ManejadorHoja(textos, lectura));
                        xml.parse(new InputSource(parte));
                        filas = lectura.filas;
                        nombre = nombre == null || !filas.isEmpty() ? actual : nombre;
                    }
                }
            }
            return resultado(hojas, nombre, filas);
        }
    }

    /** Recorre el XML de una hoja. Solo interesan las filas, las celdas y su valor guardado. */
    private static final class ManejadorHoja extends DefaultHandler {
        private final ReadOnlySharedStringsTable textos;
        private final Lectura lectura;
        private final StringBuilder valor = new StringBuilder();
        private int fila;
        private int columna;
        private String tipo;
        private boolean leyendo;
        private boolean fonetico;

        ManejadorHoja(ReadOnlySharedStringsTable textos, Lectura lectura) {
            this.textos = textos;
            this.lectura = lectura;
        }

        @Override
        public void startElement(String uri, String local, String completo, Attributes atributos) {
            switch (local) {
                case "row" -> {
                    String numero = atributos.getValue("r");
                    fila = numero == null ? fila + 1 : Integer.parseInt(numero);
                    columna = -1;
                }
                case "c" -> {
                    String referencia = atributos.getValue("r");
                    columna = referencia == null ? columna + 1 : new CellReference(referencia).getCol();
                    tipo = atributos.getValue("t");
                    valor.setLength(0);
                }
                case "rPh" -> fonetico = true;
                case "v", "t" -> leyendo = !fonetico;
                default -> { }
            }
        }

        @Override
        public void characters(char[] letras, int inicio, int largo) {
            if (leyendo && valor.length() < TEXTO_MAXIMO) {
                valor.append(letras, inicio, Math.min(largo, TEXTO_MAXIMO));
            }
        }

        @Override
        public void endElement(String uri, String local, String completo) {
            switch (local) {
                case "v", "t" -> leyendo = false;
                case "rPh" -> fonetico = false;
                case "c" -> lectura.celda(columna, texto());
                case "row" -> lectura.terminarFila(fila);
                default -> { }
            }
        }

        private String texto() {
            String leido = valor.toString();
            if (leido.isEmpty()) {
                return "";
            }
            return switch (tipo == null ? "n" : tipo) {
                case "s" -> textos.getItemAt(Integer.parseInt(leido.strip())).getString();
                case "n" -> numero(leido.strip());
                case "e" -> "";
                default -> leido;
            };
        }
    }

    // ───────────── .xls (Excel 97-2003) ─────────────

    private static Hoja leerXls(Path archivo, String pedida, int filasMaximas) throws IOException {
        try (POIFSFileSystem sistema = new POIFSFileSystem(archivo.toFile(), true)) {
            if (sistema.getRoot().hasEntryCaseInsensitive("EncryptedPackage")) {
                throw conClave();
            }
            try (HSSFWorkbook libro = new HSSFWorkbook(sistema)) {
                List<String> hojas = new ArrayList<>();
                String nombre = null;
                List<FilaExcel> filas = List.of();
                for (Sheet hoja : libro) {
                    hojas.add(hoja.getSheetName());
                    if (pedida == null ? filas.isEmpty() : pedida.equals(hoja.getSheetName())) {
                        Lectura lectura = new Lectura(filasMaximas);
                        for (Row fila : hoja) {
                            for (Cell celda : fila) {
                                lectura.celda(celda.getColumnIndex(), texto(celda));
                            }
                            lectura.terminarFila(fila.getRowNum() + 1);
                        }
                        filas = lectura.filas;
                        nombre = nombre == null || !filas.isEmpty() ? hoja.getSheetName() : nombre;
                    }
                }
                return resultado(hojas, nombre, filas);
            }
        }
    }

    private static String texto(Cell celda) {
        CellType tipo = celda.getCellType() == CellType.FORMULA ? celda.getCachedFormulaResultType() : celda.getCellType();
        return switch (tipo) {
            case STRING -> celda.getStringCellValue();
            case NUMERIC -> numero(Double.toString(celda.getNumericCellValue()));
            case BOOLEAN -> celda.getBooleanCellValue() ? "1" : "0";
            default -> "";
        };
    }

    // ───────────── común ─────────────

    /** Acumula las filas con algún dato. */
    private static final class Lectura {
        private final int maximo;
        private final List<FilaExcel> filas = new ArrayList<>();
        private List<String> actual = new ArrayList<>();
        private boolean conDatos;

        Lectura(int maximo) {
            this.maximo = maximo;
        }

        void celda(int columna, String texto) {
            if (columna < 0 || columna >= COLUMNAS_MAXIMAS || texto == null || texto.isBlank()) {
                return;
            }
            while (actual.size() <= columna) {
                actual.add("");
            }
            actual.set(columna, texto.length() > TEXTO_MAXIMO ? texto.substring(0, TEXTO_MAXIMO) : texto);
            conDatos = true;
        }

        void terminarFila(int numero) {
            if (!conDatos) {
                return;
            }
            if (filas.size() >= maximo) {
                throw demasiadasFilas();
            }
            filas.add(new FilaExcel(numero, List.copyOf(actual)));
            actual = new ArrayList<>();
            conDatos = false;
        }
    }

    /**
     * Número completo, sin notación científica. Los decimales llevan coma para que una cédula o un teléfono
     * con decimales se rechace, en lugar de convertirse en otro número al quitarle los puntos.
     */
    static String numero(String guardado) {
        try {
            BigDecimal numero = new BigDecimal(guardado).stripTrailingZeros();
            if (Math.abs((long) numero.scale()) + numero.precision() > CIFRAS_MAXIMAS) {
                return guardado;
            }
            return numero.toPlainString().replace('.', ',');
        } catch (NumberFormatException e) {
            return guardado;
        }
    }

    private static Hoja resultado(List<String> hojas, String nombre, List<FilaExcel> filas) {
        if (nombre == null) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "HOJA_NO_EXISTE", "La hoja elegida no existe en el archivo.");
        }
        return new Hoja(hojas, nombre, filas);
    }

    private static void borrar(Path temporal) {
        if (temporal == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporal);
        } catch (IOException e) {
            LOG.warn("No se pudo borrar el archivo temporal de la importación {}", temporal.getFileName());
            temporal.toFile().deleteOnExit();
        }
    }

    public static ErrorNegocio invalido() {
        return new ErrorNegocio(HttpStatus.BAD_REQUEST, "ARCHIVO_INVALIDO",
            "El archivo está dañado o no es de Excel. Ábralo en Excel y guárdelo como libro de Excel (.xlsx).");
    }

    public static ErrorNegocio demasiadasFilas() {
        return new ErrorNegocio(HttpStatus.BAD_REQUEST, "DEMASIADAS_FILAS",
            "El archivo supera el máximo de 50 000 filas. Divídalo en varios archivos.");
    }

    private static ErrorNegocio conClave() {
        return new ErrorNegocio(HttpStatus.BAD_REQUEST, "ARCHIVO_CON_CLAVE",
            "El archivo está protegido con contraseña. Quítela en Excel y vuelva a cargarlo.");
    }
}
