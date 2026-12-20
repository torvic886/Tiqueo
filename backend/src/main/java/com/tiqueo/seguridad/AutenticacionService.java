package com.tiqueo.seguridad;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.seguridad.config.SeguridadProperties;
import com.tiqueo.seguridad.dominio.Rol;
import com.tiqueo.seguridad.dominio.Usuario;
import com.tiqueo.seguridad.infra.BloqueosJdbc;
import com.tiqueo.seguridad.infra.UsuarioRepository;

/**
 * Inicio de sesión, primer administrador, cambio de contraseña y desbloqueo (RF-SEG-01, 02, 04, 06).
 *
 * <p>Los métodos que pueden fallar por credenciales no deshacen la transacción ante
 * {@link ErrorNegocio}: el intento fallido y su auditoría deben quedar guardados.
 */
@Service
public class AutenticacionService {

    static final String ENTIDAD = "USUARIO";

    private final UsuarioRepository usuarios;
    private final BloqueosJdbc bloqueos;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoria;
    private final SeguridadProperties propiedades;
    private final PoliticaPasswords politica;
    private final Clock clock;
    private final String hashFicticio;

    AutenticacionService(UsuarioRepository usuarios, BloqueosJdbc bloqueos, PasswordEncoder passwordEncoder,
                         AuditoriaService auditoria, SeguridadProperties propiedades, PoliticaPasswords politica,
                         Clock clock) {
        this.politica = politica;
        this.usuarios = usuarios;
        this.bloqueos = bloqueos;
        this.passwordEncoder = passwordEncoder;
        this.auditoria = auditoria;
        this.propiedades = propiedades;
        this.clock = clock;
        // Se compara contra este hash cuando el usuario no existe, para no revelar por tiempo de respuesta
        // qué usuarios existen.
        this.hashFicticio = passwordEncoder.encode("tiqueo-usuario-inexistente");
    }

    @Transactional(readOnly = true)
    public boolean requiereConfiguracionInicial() {
        return usuarios.count() == 0;
    }

    /** Crea el administrador inicial (RF-SEG-02). Solo es posible mientras no exista ningún usuario. */
    @Transactional
    public UsuarioPrincipal configurarAdministradorInicial(String usuario, String nombreCompleto, String password) {
        bloqueos.bloquearConfiguracionInicial();
        if (usuarios.count() > 0) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "YA_CONFIGURADO",
                "Tiqueo ya tiene un administrador. Inicie sesión.");
        }
        politica.validar(password, usuario);
        Usuario admin = usuarios.save(new Usuario(usuario, nombreCompleto, passwordEncoder.encode(password),
            Rol.ADM, ahora()));
        auditoria.registrarComo(admin.getId(), "USUARIO_CREADO", ENTIDAD, admin.getId(),
            Map.of("usuario", admin.getUsuario(), "rol", Rol.ADM.name(), "origen", "CONFIGURACION_INICIAL"));
        return UsuarioPrincipal.de(admin);
    }

    /** Verifica credenciales, aplicando el bloqueo tras intentos fallidos (D-33). */
    @Transactional(noRollbackFor = ErrorNegocio.class)
    public UsuarioPrincipal autenticar(String usuario, String password) {
        Usuario encontrado = usuarios.findByUsuario(Usuario.normalizar(usuario)).orElse(null);
        if (encontrado == null) {
            passwordEncoder.matches(password, hashFicticio);
            auditoria.registrarComo(null, "LOGIN_FALLIDO", ENTIDAD, null,
                Map.of("usuario", Usuario.normalizar(usuario), "motivo", "USUARIO_DESCONOCIDO"));
            throw credencialesInvalidas();
        }
        verificarPassword(encontrado, password, "LOGIN_FALLIDO");
        if (!encontrado.passwordTemporalVigente(ahora())) {
            auditoria.registrarComo(encontrado.getId(), "LOGIN_FALLIDO", ENTIDAD, encontrado.getId(),
                Map.of("motivo", "PASSWORD_TEMPORAL_VENCIDA"));
            throw new ErrorNegocio(HttpStatus.UNAUTHORIZED, "PASSWORD_TEMPORAL_VENCIDA",
                "La contraseña temporal venció o ya se usó. Pida al administrador una nueva.");
        }
        encontrado.consumirPasswordTemporal(ahora());
        auditoria.registrarComo(encontrado.getId(), "LOGIN_OK", ENTIDAD, encontrado.getId(), Map.of());
        return UsuarioPrincipal.de(encontrado);
    }

    /** Desbloquea la pantalla tras inactividad pidiendo la contraseña (05_FLUJOS F8). */
    @Transactional(noRollbackFor = ErrorNegocio.class)
    public void verificarParaDesbloquear(Long usuarioId, String password) {
        Usuario usuario = obtener(usuarioId);
        verificarPassword(usuario, password, "DESBLOQUEO_FALLIDO");
        auditoria.registrarComo(usuarioId, "PANTALLA_DESBLOQUEADA", ENTIDAD, usuarioId, Map.of());
    }

    @Transactional(noRollbackFor = ErrorNegocio.class)
    public void cambiarPassword(Long usuarioId, String actual, String nueva) {
        Usuario usuario = obtener(usuarioId);
        verificarPassword(usuario, actual, "CAMBIO_PASSWORD_FALLIDO");
        politica.validar(nueva, usuario.getUsuario());
        if (passwordEncoder.matches(nueva, usuario.getPasswordHash())) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "PASSWORD_REPETIDA",
                "La nueva contraseña debe ser distinta de la actual.");
        }
        usuario.cambiarPassword(passwordEncoder.encode(nueva), ahora());
        auditoria.registrarComo(usuarioId, "PASSWORD_CAMBIADA", ENTIDAD, usuarioId, Map.of());
    }

    /** Datos actualizados del usuario en sesión (el principal de la sesión puede estar desactualizado). */
    @Transactional(readOnly = true)
    public DatosUsuario datosDe(Long usuarioId) {
        Usuario usuario = obtener(usuarioId);
        return new DatosUsuario(usuario.getId(), usuario.getUsuario(), usuario.getNombreCompleto(),
            usuario.getRol(), usuario.isActivo(), usuario.isDebeCambiarPassword());
    }

    /** Datos del usuario si existe, sin lanzar errores (lo usa el filtro que verifica la sesión). */
    @Transactional(readOnly = true)
    public java.util.Optional<DatosUsuario> buscarDatos(Long usuarioId) {
        return usuarios.findById(usuarioId).map(usuario -> new DatosUsuario(usuario.getId(), usuario.getUsuario(),
            usuario.getNombreCompleto(), usuario.getRol(), usuario.isActivo(), usuario.isDebeCambiarPassword()));
    }

    /** Vista de solo lectura del usuario, para otras capas. */
    public record DatosUsuario(Long id, String usuario, String nombreCompleto, Rol rol, boolean activo,
                               boolean debeCambiarPassword) {
    }

    private void verificarPassword(Usuario usuario, String password, String accionFallo) {
        Instant ahora = ahora();
        if (!usuario.isActivo()) {
            passwordEncoder.matches(password, hashFicticio);
            auditoria.registrarComo(usuario.getId(), accionFallo, ENTIDAD, usuario.getId(),
                Map.of("motivo", "USUARIO_INACTIVO"));
            throw new ErrorNegocio(HttpStatus.UNAUTHORIZED, "USUARIO_INACTIVO",
                "El usuario está desactivado. Consulte con el administrador.");
        }
        if (usuario.estaBloqueado(ahora)) {
            throw usuarioBloqueado(usuario, ahora);
        }
        if (password == null || !passwordEncoder.matches(password, usuario.getPasswordHash())) {
            boolean seBloqueo = usuario.registrarIntentoFallido(ahora, propiedades.intentosMaximos(),
                propiedades.bloqueo());
            auditoria.registrarComo(usuario.getId(), accionFallo, ENTIDAD, usuario.getId(),
                Map.of("motivo", "PASSWORD_INCORRECTA"));
            if (seBloqueo) {
                auditoria.registrarComo(usuario.getId(), "USUARIO_BLOQUEADO", ENTIDAD, usuario.getId(),
                    Map.of("minutos", propiedades.bloqueo().toMinutes()));
                throw usuarioBloqueado(usuario, ahora);
            }
            throw new ErrorNegocio(HttpStatus.UNAUTHORIZED, "CREDENCIALES_INVALIDAS",
                "Usuario o contraseña incorrectos.",
                Map.of("intentosRestantes", usuario.intentosRestantes(propiedades.intentosMaximos())));
        }
        usuario.registrarIngresoCorrecto(ahora);
    }

    private static ErrorNegocio credencialesInvalidas() {
        return new ErrorNegocio(HttpStatus.UNAUTHORIZED, "CREDENCIALES_INVALIDAS",
            "Usuario o contraseña incorrectos.");
    }

    private static ErrorNegocio usuarioBloqueado(Usuario usuario, Instant ahora) {
        long minutos = usuario.minutosDeBloqueoRestantes(ahora);
        return new ErrorNegocio(HttpStatus.UNAUTHORIZED, "USUARIO_BLOQUEADO",
            "Usuario bloqueado por " + minutos + (minutos == 1 ? " minuto." : " minutos."),
            Map.of("minutosRestantes", minutos));
    }

    /** Reglas de contraseña (04_ARQUITECTURA §5): mínimo 8 caracteres; BCrypt admite hasta 72 bytes. */
    private Usuario obtener(Long usuarioId) {
        return usuarios.findById(usuarioId).orElseThrow(() -> new ErrorNegocio(HttpStatus.UNAUTHORIZED,
            "SESION_INVALIDA", "La sesión ya no es válida. Inicie sesión de nuevo."));
    }

    private Instant ahora() {
        return clock.instant();
    }
}
