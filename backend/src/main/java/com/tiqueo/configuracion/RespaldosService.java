package com.tiqueo.configuracion;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import java.util.stream.Stream;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.DatosRestaurados;
import com.tiqueo.compartido.Mantenimiento;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.TiempoConfig;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.configuracion.ConsultaRespaldos.Copia;
import com.tiqueo.configuracion.ConsultaRespaldos.Estado;
import com.tiqueo.configuracion.ConsultaRespaldos.Falla;
import com.tiqueo.configuracion.ConsultaRespaldos.Respaldo;
import com.tiqueo.configuracion.ConsultaRespaldos.Restauracion;
import com.tiqueo.configuracion.config.RespaldosProperties;
import com.tiqueo.configuracion.dominio.ArchivoRespaldo;
import com.tiqueo.configuracion.dominio.Retencion;
import com.tiqueo.configuracion.infra.ConfiguracionJdbc;
import com.tiqueo.configuracion.infra.HerramientasPostgres;
import com.tiqueo.configuracion.infra.HerramientasPostgres.FalloPostgres;
import com.tiqueo.configuracion.infra.UnidadesExtraibles;
import com.tiqueo.configuracion.infra.UnidadesExtraibles.Unidad;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Respaldos (RF-CFG-02 a 05, 05_FLUJOS §F9). La lista sale de los archivos de la carpeta, no de la base de datos:
 * así sigue completa después de restaurar, y aparece también un respaldo traído de otro equipo.
 */
@Service
public class RespaldosService {

    private static final Logger LOG = LoggerFactory.getLogger(RespaldosService.class);
    private static final String CARPETA = "carpeta_respaldos";
    private static final String HORA = "hora_respaldo";
    private static final LocalTime HORA_POR_DEFECTO = LocalTime.of(8, 0);
    private static final Duration ESPERA_TRAS_FALLA = Duration.ofHours(1);
    private static final String CONFIRMACION = "RESTAURAR";
    private static final String PARCIAL = ".parcial";
    private static final String APARTADO = ".restaurando";

    private final RespaldosProperties propiedades;
    private final ConfiguracionJdbc configuracion;
    private final HerramientasPostgres postgres;
    private final UnidadesExtraibles usb;
    private final AuditoriaService auditoria;
    private final Mantenimiento mantenimiento;
    private final Flyway flyway;
    private final DataSource conexiones;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    /** Solo una operación de respaldo a la vez. */
    private final ReentrantLock turno = new ReentrantLock();
    private volatile Falla falla;

    RespaldosService(RespaldosProperties propiedades, ConfiguracionJdbc configuracion, HerramientasPostgres postgres,
                     UnidadesExtraibles usb, AuditoriaService auditoria, Mantenimiento mantenimiento, Flyway flyway,
                     DataSource conexiones, ApplicationEventPublisher eventos, Clock clock) {
        this.propiedades = propiedades;
        this.configuracion = configuracion;
        this.postgres = postgres;
        this.usb = usb;
        this.auditoria = auditoria;
        this.mantenimiento = mantenimiento;
        this.flyway = flyway;
        this.conexiones = conexiones;
        this.eventos = eventos;
        this.clock = clock;
    }

    // ───────────── consulta y ajustes ─────────────

    public Estado estado() {
        Lugar lugar = lugar();
        List<Respaldo> respaldos;
        Falla ultima = falla;
        try {
            respaldos = archivos(lugar.carpeta()).stream().map(a -> respaldo(lugar.carpeta(), a)).toList();
        } catch (IOException e) {
            respaldos = List.of();
            ultima = new Falla(clock.instant(), "No se puede abrir la carpeta de respaldos.");
        }
        return new Estado(lugar.carpeta().toString(), lugar.hora(), propiedades.automatico(), ultima, respaldos);
    }

    /** Aviso para la barra superior: el último intento falló y todavía no hay uno correcto después. */
    public Optional<Falla> falla() {
        return Optional.ofNullable(falla);
    }

    public Estado configurar(String carpeta, String hora) {
        Lugar actual = lugar();
        Map<String, String> errores = new LinkedHashMap<>();
        Path nuevaCarpeta = validarCarpeta(carpeta, errores);
        LocalTime nuevaHora = validarHora(hora, errores);
        if (!errores.isEmpty()) {
            throw ErrorNegocio.validacion(errores);
        }
        Map<String, Object> antes = new LinkedHashMap<>();
        Map<String, Object> despues = new LinkedHashMap<>();
        Long usuario = SesionActual.usuarioIdObligatorio();
        if (!nuevaCarpeta.equals(actual.carpeta())) {
            configuracion.guardarTexto(CARPETA, nuevaCarpeta.toString(), usuario);
            antes.put("carpeta", actual.carpeta().toString());
            despues.put("carpeta", nuevaCarpeta.toString());
        }
        if (!nuevaHora.equals(actual.hora())) {
            configuracion.guardarTexto(HORA, nuevaHora.toString(), usuario);
            antes.put("hora", actual.hora().toString());
            despues.put("hora", nuevaHora.toString());
        }
        if (!despues.isEmpty()) {
            falla = null;
            auditoria.registrar("CONFIGURACION_EDITADA", "CONFIGURACION", null,
                Map.of("antes", antes, "despues", despues));
        }
        return estado();
    }

    // ───────────── respaldar ─────────────

    public Respaldo respaldarAhora() {
        return porTurno(() -> respaldar(false));
    }

    /**
     * Hace el respaldo diario si ya pasó la hora y no hay ninguno desde entonces. Si el equipo estaba apagado, se
     * hace al encenderlo. Después de una falla espera una hora antes de insistir.
     */
    public void respaldarSiCorresponde() {
        if (!turno.tryLock()) {
            return;
        }
        try {
            Lugar lugar = lugar();
            LocalDateTime ahora = ahora();
            LocalDateTime programado = ahora.toLocalDate().atTime(lugar.hora());
            if (programado.isAfter(ahora)) {
                programado = programado.minusDays(1);
            }
            Falla ultima = falla;
            if (ultima != null && clock.instant().isBefore(ultima.momento().plus(ESPERA_TRAS_FALLA))) {
                return;
            }
            List<ArchivoRespaldo> hechos = Files.isDirectory(lugar.carpeta()) ? archivos(lugar.carpeta()) : List.of();
            // Los previos no cuentan: guardan los datos que una restauración reemplazó.
            LocalDateTime desde = programado;
            if (hechos.stream().noneMatch(h -> !h.previo() && !h.fecha().isBefore(desde))) {
                respaldar(false);
            }
        } catch (IOException | RuntimeException e) {
            // respaldar() ya registró la falla; aquí solo se evita detener la tarea programada.
            LOG.warn("No se hizo el respaldo diario: {}", e.getMessage());
        } finally {
            turno.unlock();
        }
    }

    private Respaldo respaldar(boolean previo) {
        Path carpeta = lugar().carpeta();
        Path parcial = null;
        try {
            Files.createDirectories(carpeta);
            borrarRestos(carpeta, PARCIAL);
            if (!previo) {
                borrarRestos(carpeta, APARTADO);
            }
            ArchivoRespaldo archivo = libre(carpeta, previo);
            parcial = carpeta.resolve(archivo.nombre() + PARCIAL);
            postgres.respaldar(parcial);
            postgres.comprobar(parcial);
            mover(parcial, carpeta.resolve(archivo.nombre()));
            falla = null;
            Respaldo hecho = respaldo(carpeta, archivo);
            auditoria.registrar("RESPALDO_CREADO", "RESPALDO", null, Map.of("archivo", archivo.nombre()));
            LOG.info("Respaldo {} ({} bytes)", archivo.nombre(), hecho.bytes());
            aplicarRetencion(carpeta);
            return hecho;
        } catch (IOException | FalloPostgres e) {
            LOG.error("Falló el respaldo en {}", carpeta, e);
            if (parcial != null) {
                borrar(parcial);
            }
            String mensaje = e instanceof IOException
                ? "No se pudo escribir en la carpeta de respaldos. Revise que exista y que el disco tenga espacio."
                : "No se pudo copiar la base de datos.";
            falla = new Falla(clock.instant(), mensaje);
            auditoria.registrar("RESPALDO_FALLIDO", "RESPALDO", null, Map.of("motivo", mensaje));
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RESPALDO_FALLIDO", mensaje);
        }
    }

    private void aplicarRetencion(Path carpeta) throws IOException {
        for (ArchivoRespaldo sobrante : Retencion.sobrantes(archivos(carpeta))) {
            borrar(carpeta.resolve(sobrante.nombre()));
            LOG.info("Respaldo {} borrado por antigüedad", sobrante.nombre());
        }
    }

    // ───────────── copiar a USB ─────────────

    public List<Unidad> unidades() {
        return usb.conectadas();
    }

    /** Copia el respaldo y lo vuelve a leer desde la memoria para comprobar que llegó entero. */
    public Copia copiarAUsb(String nombre, String ruta) {
        return porTurno(() -> {
            Path origen = existente(nombre);
            Unidad unidad = usb.conectadas().stream().filter(u -> u.ruta().equals(ruta)).findFirst()
                .orElseThrow(() -> new ErrorNegocio(HttpStatus.CONFLICT, "UNIDAD_NO_DISPONIBLE",
                    "Esa memoria USB ya no está conectada."));
            Path destino = Path.of(unidad.ruta()).resolve(nombre);
            Path parcial = Path.of(unidad.ruta()).resolve(nombre + PARCIAL);
            try {
                if (Files.size(origen) > unidad.libre()) {
                    throw new ErrorNegocio(HttpStatus.CONFLICT, "USB_SIN_ESPACIO",
                        "La memoria USB no tiene espacio suficiente.");
                }
                byte[] esperado;
                try (DigestInputStream entrada = new DigestInputStream(Files.newInputStream(origen), sha256());
                     FileChannel canal = FileChannel.open(parcial, StandardOpenOption.CREATE,
                         StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
                     OutputStream salida = Channels.newOutputStream(canal)) {
                    entrada.transferTo(salida);
                    canal.force(true);
                    esperado = entrada.getMessageDigest().digest();
                }
                if (!Arrays.equals(esperado, huella(parcial))) {
                    throw new IOException("La copia no coincide con el original");
                }
                mover(parcial, destino);
            } catch (IOException e) {
                LOG.error("Falló la copia de {} a {}", nombre, ruta, e);
                borrar(parcial);
                throw new ErrorNegocio(HttpStatus.CONFLICT, "COPIA_FALLIDA",
                    "No se pudo copiar a la memoria USB. Revise que no esté dañada ni protegida contra escritura.");
            }
            auditoria.registrar("RESPALDO_COPIADO", "RESPALDO", null,
                Map.of("archivo", nombre, "destino", unidad.ruta()));
            return new Copia(nombre, unidad.ruta());
        });
    }

    // ───────────── restaurar ─────────────

    /**
     * Reemplaza todos los datos por los del respaldo. Antes guarda los actuales; si la restauración falla, no
     * cambia nada. Al terminar cierra todas las sesiones, porque los usuarios también son los del respaldo.
     */
    public Restauracion restaurar(String nombre, String confirmacion) {
        if (!CONFIRMACION.equals(confirmacion)) {
            throw ErrorNegocio.validacion(Map.of("confirmacion", "Escriba RESTAURAR para confirmar."));
        }
        return porTurno(() -> {
            Path archivo = existente(nombre);
            comprobarParaRestaurar(archivo);
            String[] previo = new String[1];
            mantenimiento.ejecutar(() -> previo[0] = reemplazarDatos(archivo, nombre));
            return new Restauracion(nombre, previo[0]);
        });
    }

    private void comprobarParaRestaurar(Path archivo) {
        String version;
        try {
            version = postgres.comprobar(archivo);
        } catch (FalloPostgres e) {
            LOG.warn("Respaldo {} rechazado", archivo, e);
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RESPALDO_DANADO",
                "Este respaldo está dañado o incompleto y no se puede restaurar. Sus datos actuales no cambiaron.");
        }
        MigrationVersion ultima = Arrays.stream(flyway.info().all()).map(MigrationInfo::getVersion)
            .filter(Objects::nonNull).max(Comparator.naturalOrder()).orElseThrow();
        if (MigrationVersion.fromVersion(version).compareTo(ultima) > 0) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RESPALDO_MAS_NUEVO",
                "Este respaldo se hizo con una versión más nueva de Tiqueo. Actualice Tiqueo y vuelva a intentarlo.");
        }
    }

    private String reemplazarDatos(Path archivo, String nombre) {
        String usuario = configuracion.usuario(SesionActual.usuarioIdObligatorio()).orElse("");
        // La carpeta, la hora y el acceso desde la red son de este equipo, no de los datos: el respaldo puede venir
        // de otro.
        Lugar lugar = lugar();
        String accesoRed = configuracion.textos().getOrDefault(AccesoRedService.CLAVE, "false");
        Path carpeta = lugar.carpeta();
        // La copia previa puede activar la retención; el archivo elegido se aparta para que nunca se borre antes.
        String previo;
        Path apartado = carpeta.resolve(nombre + APARTADO);
        try {
            Files.copy(archivo, apartado, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RESTAURACION_FALLIDA",
                "No se pudo preparar la restauración: revise el espacio del disco. Sus datos no cambiaron.");
        }
        try {
            previo = respaldar(true).archivo();
            cargar(apartado, carpeta.resolve(previo));
        } finally {
            borrar(apartado);
        }
        Long mismo = configuracion.idDeUsuario(usuario).orElse(null);
        configuracion.guardarTexto(CARPETA, carpeta.toString(), mismo);
        configuracion.guardarTexto(HORA, lugar.hora().toString(), mismo);
        configuracion.guardarTexto(AccesoRedService.CLAVE, accesoRed, mismo);
        auditoria.registrarComo(mismo, "RESPALDO_RESTAURADO", "RESPALDO", null,
            Map.of("archivo", nombre, "previo", previo, "usuario", usuario));
        LOG.info("Respaldo {} restaurado por {}; datos anteriores en {}", nombre, usuario, previo);
        return previo;
    }

    /** Carga el respaldo y, si es de una versión anterior, lo pone al día. Si eso falla, vuelve a los datos previos. */
    private void cargar(Path respaldo, Path previo) {
        try {
            postgres.restaurar(respaldo);
        } catch (FalloPostgres e) {
            LOG.error("Falló la restauración; los datos no cambiaron", e);
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RESTAURACION_FALLIDA",
                "No se pudo restaurar el respaldo. Sus datos actuales no cambiaron.");
        }
        try {
            flyway.migrate();
        } catch (RuntimeException e) {
            LOG.error("El respaldo no se pudo poner al día; se vuelve a los datos previos", e);
            postgres.restaurar(previo);
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RESTAURACION_FALLIDA",
                "El respaldo no es compatible con esta versión de Tiqueo. Se dejaron los datos que tenía.");
        } finally {
            renovarConexiones();
            mantenimiento.cerrarSesiones();
            eventos.publishEvent(new DatosRestaurados());
        }
    }

    /** Las conexiones abiertas recuerdan consultas preparadas sobre tablas que ya no existen. */
    private void renovarConexiones() {
        if (conexiones instanceof HikariDataSource hikari && hikari.getHikariPoolMXBean() != null) {
            hikari.getHikariPoolMXBean().softEvictConnections();
        }
    }

    // ───────────── archivos ─────────────

    private record Lugar(Path carpeta, LocalTime hora) {
    }

    private Lugar lugar() {
        Map<String, String> textos = configuracion.textos();
        String carpeta = textos.get(CARPETA);
        String hora = textos.get(HORA);
        return new Lugar(carpeta == null ? Path.of(propiedades.carpeta()).toAbsolutePath().normalize() : Path.of(carpeta),
            hora == null ? HORA_POR_DEFECTO : LocalTime.parse(hora));
    }

    private LocalDateTime ahora() {
        return LocalDateTime.ofInstant(clock.instant(), TiempoConfig.ZONA_COLOMBIA);
    }

    /** Respaldos de la carpeta, del más reciente al más antiguo. */
    private static List<ArchivoRespaldo> archivos(Path carpeta) throws IOException {
        if (!Files.exists(carpeta)) {
            return List.of();
        }
        try (Stream<Path> todos = Files.list(carpeta)) {
            return todos.filter(Files::isRegularFile)
                .flatMap(p -> ArchivoRespaldo.de(p.getFileName().toString()).stream())
                .sorted(Comparator.comparing(ArchivoRespaldo::fecha).thenComparing(ArchivoRespaldo::nombre).reversed())
                .toList();
        }
    }

    private static Respaldo respaldo(Path carpeta, ArchivoRespaldo archivo) {
        long bytes = 0;
        try {
            bytes = Files.size(carpeta.resolve(archivo.nombre()));
        } catch (IOException e) {
            LOG.debug("No se pudo medir {}", archivo.nombre(), e);
        }
        return new Respaldo(archivo.nombre(), archivo.fecha().atZone(TiempoConfig.ZONA_COLOMBIA).toInstant(), bytes,
            archivo.previo());
    }

    private ArchivoRespaldo libre(Path carpeta, boolean previo) {
        LocalDateTime minuto = ahora().truncatedTo(ChronoUnit.MINUTES);
        int orden = 1;
        ArchivoRespaldo archivo = ArchivoRespaldo.nuevo(minuto, orden, previo);
        while (Files.exists(carpeta.resolve(archivo.nombre()))) {
            archivo = ArchivoRespaldo.nuevo(minuto, ++orden, previo);
        }
        return archivo;
    }

    /** El nombre debe tener el formato de Tiqueo: así no se puede pedir otro archivo del equipo. */
    private Path existente(String nombre) {
        Path archivo = ArchivoRespaldo.de(nombre).map(a -> lugar().carpeta().resolve(a.nombre())).orElse(null);
        if (archivo == null || !Files.isRegularFile(archivo)) {
            throw new ErrorNegocio(HttpStatus.NOT_FOUND, "RESPALDO_NO_EXISTE", "Ese respaldo ya no está en la carpeta.");
        }
        return archivo;
    }

    /** Restos de un respaldo o una restauración que se cortó, por ejemplo por un apagón. */
    private static void borrarRestos(Path carpeta, String sufijo) throws IOException {
        try (Stream<Path> todos = Files.list(carpeta)) {
            todos.filter(p -> {
                String nombre = p.getFileName().toString();
                return nombre.endsWith(sufijo)
                    && ArchivoRespaldo.de(nombre.substring(0, nombre.length() - sufijo.length())).isPresent();
            }).toList().forEach(RespaldosService::borrar);
        }
    }

    private static void borrar(Path archivo) {
        try {
            Files.deleteIfExists(archivo);
        } catch (IOException e) {
            LOG.warn("No se pudo borrar {}", archivo, e);
        }
    }

    private static void mover(Path origen, Path destino) throws IOException {
        try {
            Files.move(origen, destino, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(origen, destino, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static byte[] huella(Path archivo) throws IOException {
        try (InputStream entrada = Files.newInputStream(archivo);
             DigestInputStream lectura = new DigestInputStream(entrada, sha256())) {
            lectura.transferTo(OutputStream.nullOutputStream());
            return lectura.getMessageDigest().digest();
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ───────────── validación ─────────────

    private static Path validarCarpeta(String texto, Map<String, String> errores) {
        String mensaje = "Escriba la ruta completa de una carpeta, por ejemplo D:\\Respaldos.";
        try {
            Path carpeta = Path.of(texto == null ? "" : texto.strip()).normalize();
            if (!carpeta.isAbsolute()) {
                errores.put("carpeta", mensaje);
                return carpeta;
            }
            Files.createDirectories(carpeta);
            Files.delete(Files.createTempFile(carpeta, "tiqueo", ".prueba"));
            return carpeta;
        } catch (InvalidPathException e) {
            errores.put("carpeta", mensaje);
        } catch (IOException e) {
            errores.put("carpeta", "Tiqueo no puede escribir en esa carpeta. Elija otra.");
        }
        return null;
    }

    private static LocalTime validarHora(String texto, Map<String, String> errores) {
        try {
            return LocalTime.parse(texto == null ? "" : texto).truncatedTo(ChronoUnit.MINUTES);
        } catch (DateTimeParseException e) {
            errores.put("hora", "Escriba una hora entre 00:00 y 23:59.");
            return null;
        }
    }

    private <T> T porTurno(Supplier<T> tarea) {
        if (!turno.tryLock()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RESPALDO_EN_CURSO",
                "Hay otro respaldo en curso. Espere a que termine.");
        }
        try {
            return tarea.get();
        } finally {
            turno.unlock();
        }
    }
}
