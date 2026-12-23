package com.tiqueo.importacion;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.tiqueo.clientes.ClienteExistente;
import com.tiqueo.clientes.ImportacionClientes;
import com.tiqueo.clientes.ImportacionClientes.Alta;
import com.tiqueo.clientes.dominio.DatosCliente;
import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.DatosRestaurados;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.importacion.ConsultaImportacion.Archivo;
import com.tiqueo.importacion.ConsultaImportacion.Columna;
import com.tiqueo.importacion.ConsultaImportacion.Fila;
import com.tiqueo.importacion.ConsultaImportacion.PaginaFilas;
import com.tiqueo.importacion.ConsultaImportacion.PaginaImportaciones;
import com.tiqueo.importacion.ConsultaImportacion.Resultado;
import com.tiqueo.importacion.ConsultaImportacion.VistaPrevia;
import com.tiqueo.importacion.dominio.Campo;
import com.tiqueo.importacion.dominio.Clasificador;
import com.tiqueo.importacion.dominio.Encabezado;
import com.tiqueo.importacion.dominio.EstadoFila;
import com.tiqueo.importacion.dominio.FilaExcel;
import com.tiqueo.importacion.dominio.FilaRevisada;
import com.tiqueo.importacion.infra.EscritorErrores;
import com.tiqueo.importacion.infra.ImportacionesJdbc;
import com.tiqueo.importacion.infra.LectorExcel;
import com.tiqueo.importacion.infra.LectorExcel.Hoja;

/**
 * Importación de clientes desde Excel (RF-IMP-01 a 07, RN-IMP-01 a 03).
 *
 * <p>El análisis vive en memoria 30 minutos (D-34) y hay uno por usuario: cargar otro archivo descarta el
 * anterior. En la base de datos solo se guardan los clientes aceptados y los totales, nunca el archivo.
 */
@Service
public class ImportacionService {

    public static final long TAMANO_MAXIMO = 10L * 1024 * 1024;
    public static final int FILAS_MAXIMAS = 50_000;
    static final Duration VIGENCIA = Duration.ofMinutes(30);
    private static final int EJEMPLOS = 3;
    private static final int PAGINA_MAXIMA = 100;

    private final LectorExcel lector;
    private final EscritorErrores escritor;
    private final ImportacionesJdbc importaciones;
    private final ImportacionClientes clientes;
    private final AuditoriaService auditoria;
    private final TransactionTemplate transaccion;
    private final Clock clock;
    private final Map<Long, Analisis> porUsuario = new ConcurrentHashMap<>();

    ImportacionService(LectorExcel lector, EscritorErrores escritor, ImportacionesJdbc importaciones,
                       ImportacionClientes clientes, AuditoriaService auditoria, PlatformTransactionManager gestor,
                       Clock clock) {
        this.lector = lector;
        this.escritor = escritor;
        this.importaciones = importaciones;
        this.clientes = clientes;
        this.auditoria = auditoria;
        this.transaccion = new TransactionTemplate(gestor);
        this.clock = clock;
    }

    /** Archivo cargado y su avance por los pasos. Se modifica siempre dentro de {@code synchronized}. */
    private static final class Analisis {
        private final String token = UUID.randomUUID().toString();
        private final Instant creado;
        private final String archivo;
        private final String hoja;
        private final List<String> titulos;
        private List<FilaExcel> filas;
        private Map<Campo, Integer> mapeo;
        private List<FilaRevisada> revisadas;
        private boolean confirmado;

        private Analisis(Instant creado, String archivo, String hoja, List<String> titulos, List<FilaExcel> filas) {
            this.creado = creado;
            this.archivo = archivo;
            this.hoja = hoja;
            this.titulos = titulos;
            this.filas = filas;
        }
    }

    // ───────────── Paso 1: archivo ─────────────

    /** Lee el archivo y propone la relación de columnas. {@code hoja}: nombre, o {@code null} para la primera con datos. */
    public Archivo cargar(String nombre, byte[] contenido, String hoja) {
        if (contenido == null || contenido.length == 0) {
            throw ErrorNegocio.validacion(Map.of("archivo", "Elija un archivo de Excel."));
        }
        if (contenido.length > TAMANO_MAXIMO) {
            throw new ErrorNegocio(HttpStatus.CONTENT_TOO_LARGE, "ARCHIVO_GRANDE",
                "El archivo supera el máximo de 10 MB.");
        }
        String archivo = nombreSeguro(nombre);
        if (!archivo.toLowerCase(java.util.Locale.ROOT).matches(".*\\.xlsx?")) {
            throw LectorExcel.invalido();
        }
        Hoja leida = lector.leer(contenido, hoja, FILAS_MAXIMAS + Encabezado.FILAS_BUSCADAS);
        if (leida.filas().isEmpty()) {
            throw sinFilas();
        }
        int posicion = Encabezado.buscar(leida.filas());
        FilaExcel encabezado = leida.filas().get(posicion);
        List<FilaExcel> filas = List.copyOf(leida.filas().subList(posicion + 1, leida.filas().size()));
        if (filas.isEmpty()) {
            throw sinFilas();
        }
        if (filas.size() > FILAS_MAXIMAS) {
            throw LectorExcel.demasiadasFilas();
        }
        int ancho = Math.max(encabezado.celdas().size(),
            filas.stream().mapToInt(f -> f.celdas().size()).max().orElse(0));
        List<String> titulos = new ArrayList<>();
        List<Columna> columnas = new ArrayList<>();
        for (int i = 0; i < ancho; i++) {
            int columna = i;
            String titulo = encabezado.celda(i).strip();
            List<String> ejemplos = filas.stream().map(f -> f.celda(columna)).filter(v -> !v.isBlank())
                .limit(EJEMPLOS).toList();
            titulos.add(titulo);
            if (!titulo.isEmpty() || !ejemplos.isEmpty()) {
                columnas.add(new Columna(i, LectorExcel.letra(i), titulo, ejemplos));
            }
        }
        Map<String, Integer> propuesto = new LinkedHashMap<>();
        Encabezado.proponer(titulos, importaciones.ultimoMapeo()).forEach((c, i) -> propuesto.put(c.clave(), i));

        Instant ahora = clock.instant();
        porUsuario.values().removeIf(a -> vencido(a, ahora));
        Analisis analisis = new Analisis(ahora, archivo, leida.nombre(), titulos, filas);
        porUsuario.put(SesionActual.usuarioIdObligatorio(), analisis);
        return new Archivo(analisis.token, archivo, leida.hojas(), leida.nombre(), encabezado.numero(), filas.size(),
            columnas, propuesto);
    }

    // ───────────── Pasos 2 y 3: columnas y vista previa ─────────────

    /** Clasifica las filas con la relación elegida. No guarda nada. */
    public VistaPrevia clasificar(String token, Map<String, Integer> relacion) {
        Analisis analisis = vigente(token);
        synchronized (analisis) {
            verificarSinConfirmar(analisis);
            Map<Campo, Integer> mapeo = validarMapeo(relacion, analisis.titulos.size());
            analisis.mapeo = mapeo;
            analisis.revisadas = revisar(analisis);
            Map<EstadoFila, Integer> contadores = new EnumMap<>(EstadoFila.class);
            for (EstadoFila estado : EstadoFila.values()) {
                contadores.put(estado, 0);
            }
            analisis.revisadas.forEach(f -> contadores.merge(f.estado(), 1, Integer::sum));
            return new VistaPrevia(analisis.revisadas.size(), contadores);
        }
    }

    public PaginaFilas filas(String token, EstadoFila estado, int pagina, int tamano) {
        List<FilaRevisada> elegidas = revisadas(vigente(token)).stream().filter(f -> f.estado() == estado).toList();
        int tamanoSeguro = Math.clamp(tamano, 1, PAGINA_MAXIMA);
        int paginaSegura = Math.max(0, pagina);
        List<Fila> elementos = elegidas.stream().skip((long) paginaSegura * tamanoSeguro).limit(tamanoSeguro)
            .map(ImportacionService::paraMostrar).toList();
        return new PaginaFilas(elementos, elegidas.size(), paginaSegura, tamanoSeguro);
    }

    // ───────────── Paso 4: resultado ─────────────

    /**
     * Crea los clientes nuevos y actualiza solo los aceptados (RN-IMP-01). Se actualizan todos los que tienen
     * cambios menos las excepciones, o ninguno salvo las excepciones.
     *
     * @param actualizarTodas decisión general; por defecto se omiten
     * @param excepciones números de fila con la decisión contraria a la general
     */
    public Resultado confirmar(String token, boolean actualizarTodas, Set<Integer> excepciones) {
        Analisis analisis = vigente(token);
        synchronized (analisis) {
            verificarSinConfirmar(analisis);
            if (analisis.revisadas == null) {
                throw sinRevisar();
            }
            Resultado resultado = transaccion.execute(estado -> guardar(analisis, actualizarTodas, excepciones));
            analisis.confirmado = true;
            // Ya no hacen falta los datos: solo quedan las filas con error, para descargarlas.
            analisis.filas = List.of();
            analisis.revisadas = analisis.revisadas.stream().filter(f -> f.estado().esError()).toList();
            return resultado;
        }
    }

    private Resultado guardar(Analisis analisis, boolean actualizarTodas, Set<Integer> excepciones) {
        // Desde la vista previa pudo cambiar algún cliente: se bloquea y se vuelve a comprobar.
        clientes.bloquearCambios();
        List<FilaRevisada> nuevas = analisis.revisadas.stream().filter(f -> f.estado() == EstadoFila.NUEVA).toList();
        List<FilaRevisada> aceptadas = analisis.revisadas.stream()
            .filter(f -> f.estado() == EstadoFila.CON_CAMBIOS)
            .filter(f -> actualizarTodas != excepciones.contains(f.original().numero())).toList();
        List<String> cedulas = new ArrayList<>();
        nuevas.forEach(f -> cedulas.add(f.datos().cedula()));
        aceptadas.forEach(f -> cedulas.add(f.existente().datos().cedula()));
        Map<String, ClienteExistente> ahora = clientes.existentes(cedulas);

        List<Alta> altas = nuevas.stream().filter(f -> !ahora.containsKey(f.datos().cedula()))
            .map(f -> new Alta(f.datos(), f.autoriza())).toList();
        List<ImportacionClientes.Cambio> cambios = aceptadas.stream()
            .filter(f -> f.existente().equals(ahora.get(f.datos().cedula())))
            .map(f -> new ImportacionClientes.Cambio(f.existente(), f.datos(), f.autoriza(),
                f.cambios().stream().map(FilaRevisada.Cambio::campo).toList())).toList();

        int total = analisis.revisadas.size();
        int conError = (int) analisis.revisadas.stream().filter(f -> f.estado().esError()).count();
        int omitidos = total - conError - altas.size() - cambios.size();
        int porCambio = nuevas.size() + aceptadas.size() - altas.size() - cambios.size();

        Map<String, String> titulos = new LinkedHashMap<>();
        analisis.mapeo.forEach((campo, columna) -> titulos.put(campo.clave(), analisis.titulos.get(columna)));
        long id = importaciones.insertar(analisis.archivo, analisis.hoja, titulos, total, altas.size(), cambios.size(),
            omitidos, conError, SesionActual.usuarioIdObligatorio(), clock.instant());
        clientes.guardar(id, altas, cambios);

        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("creados", altas.size());
        detalle.put("actualizados", cambios.size());
        detalle.put("omitidos", omitidos);
        detalle.put("conError", conError);
        auditoria.registrar("CLIENTES_IMPORTADOS", "IMPORTACION", id, detalle);
        return new Resultado(id, total, altas.size(), cambios.size(), omitidos, conError, porCambio);
    }

    /** Filas con error, con sus columnas originales y el motivo, para corregirlas y volver a cargarlas (RF-IMP-05). */
    public byte[] excelDeErrores(String token) {
        Analisis analisis = vigente(token);
        return escritor.escribir(analisis.titulos,
            revisadas(analisis).stream().filter(f -> f.estado().esError()).toList());
    }

    @Transactional(readOnly = true)
    public PaginaImportaciones historial(int pagina, int tamano) {
        int tamanoSeguro = Math.clamp(tamano, 1, PAGINA_MAXIMA);
        int paginaSegura = Math.max(0, pagina);
        return new PaginaImportaciones(importaciones.listar(tamanoSeguro, (long) paginaSegura * tamanoSeguro),
            importaciones.contar(), paginaSegura, tamanoSeguro);
    }

    // ───────────── apoyo ─────────────

    private List<FilaRevisada> revisar(Analisis analisis) {
        Set<String> cedulas = new HashSet<>();
        for (FilaExcel fila : analisis.filas) {
            String cedula = DatosCliente.normalizarCedula(fila.celda(analisis.mapeo.get(Campo.CEDULA)));
            if (DatosCliente.cedulaValida(cedula)) {
                cedulas.add(cedula);
            }
        }
        return Clasificador.clasificar(analisis.filas, analisis.mapeo, clientes.existentes(cedulas));
    }

    private Analisis vigente(String token) {
        Analisis analisis = porUsuario.get(SesionActual.usuarioIdObligatorio());
        if (analisis == null || !analisis.token.equals(token) || vencido(analisis, clock.instant())) {
            throw new ErrorNegocio(HttpStatus.GONE, "ANALISIS_VENCIDO",
                "La revisión de este archivo venció. Vuelva a cargarlo.");
        }
        return analisis;
    }

    /** Las revisiones en curso compararon el Excel con clientes que ya no están. */
    @EventListener(DatosRestaurados.class)
    void olvidarRevisiones() {
        porUsuario.clear();
    }

    private static boolean vencido(Analisis analisis, Instant ahora) {
        return !ahora.isBefore(analisis.creado.plus(VIGENCIA));
    }

    private static List<FilaRevisada> revisadas(Analisis analisis) {
        synchronized (analisis) {
            if (analisis.revisadas == null) {
                throw sinRevisar();
            }
            return analisis.revisadas;
        }
    }

    private static void verificarSinConfirmar(Analisis analisis) {
        if (analisis.confirmado) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "IMPORTACION_YA_HECHA", "Este archivo ya se importó.");
        }
    }

    private static Map<Campo, Integer> validarMapeo(Map<String, Integer> relacion, int columnas) {
        Map<Campo, Integer> mapeo = new EnumMap<>(Campo.class);
        Map<String, String> errores = new LinkedHashMap<>();
        Set<Integer> usadas = new HashSet<>();
        boolean enUnaColumna = relacion != null && relacion.get(Campo.NOMBRE_COMPLETO.clave()) != null;
        for (Campo campo : Campo.values()) {
            Integer columna = relacion == null ? null : relacion.get(campo.clave());
            boolean parteDelNombre = campo == Campo.NOMBRES || campo == Campo.APELLIDOS;
            if (enUnaColumna && parteDelNombre) {
                if (columna != null) {
                    errores.put(campo.clave(), "El nombre completo ya tiene su columna.");
                }
            } else if (columna == null) {
                if (campo.obligatorio()) {
                    errores.put(campo.clave(), "Elija la columna.");
                }
            } else if (columna < 0 || columna >= columnas) {
                errores.put(campo.clave(), "Esa columna no existe en el archivo.");
            } else if (!usadas.add(columna)) {
                errores.put(campo.clave(), "Esa columna ya se usó en otro campo.");
            } else {
                mapeo.put(campo, columna);
            }
        }
        if (!errores.isEmpty()) {
            throw ErrorNegocio.validacion(errores);
        }
        return mapeo;
    }

    private static Fila paraMostrar(FilaRevisada f) {
        DatosCliente d = f.datos();
        return new Fila(f.original().numero(), d.cedula(), d.nombres(), d.apellidos(), d.telefono(), f.autoriza(),
            f.estado(), f.motivo(), f.cambios());
    }

    /** Solo el nombre, sin carpetas ni caracteres de control. */
    private static String nombreSeguro(String nombre) {
        String limpio = nombre == null ? "" : nombre.replaceAll("^.*[/\\\\]", "").replaceAll("\\p{Cntrl}", "").strip();
        return limpio.length() > 255 ? limpio.substring(limpio.length() - 255) : limpio;
    }

    private static ErrorNegocio sinFilas() {
        return new ErrorNegocio(HttpStatus.BAD_REQUEST, "ARCHIVO_SIN_FILAS",
            "El archivo no tiene clientes: se necesita una fila de títulos y al menos una fila de datos.");
    }

    private static ErrorNegocio sinRevisar() {
        return new ErrorNegocio(HttpStatus.CONFLICT, "FALTAN_COLUMNAS", "Primero relacione las columnas del archivo.");
    }
}
