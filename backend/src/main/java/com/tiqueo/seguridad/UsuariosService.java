package com.tiqueo.seguridad;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.seguridad.config.SeguridadProperties;
import com.tiqueo.seguridad.dominio.Rol;
import com.tiqueo.seguridad.dominio.Usuario;
import com.tiqueo.seguridad.infra.BloqueosJdbc;
import com.tiqueo.seguridad.infra.UsuarioRepository;

/**
 * Gestión de usuarios por el administrador (RF-SEG-03 y 04). Ningún usuario se borra: se desactiva.
 * Siempre queda al menos un administrador activo, y nadie puede quitarse a sí mismo el rol ni desactivarse.
 */
@Service
public class UsuariosService {

    private final UsuarioRepository usuarios;
    private final BloqueosJdbc bloqueos;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoria;
    private final PoliticaPasswords politica;
    private final SeguridadProperties propiedades;
    private final Clock clock;

    UsuariosService(UsuarioRepository usuarios, BloqueosJdbc bloqueos, PasswordEncoder passwordEncoder,
                    AuditoriaService auditoria, PoliticaPasswords politica, SeguridadProperties propiedades,
                    Clock clock) {
        this.politica = politica;
        this.propiedades = propiedades;
        this.usuarios = usuarios;
        this.bloqueos = bloqueos;
        this.passwordEncoder = passwordEncoder;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** Vista de un usuario para la pantalla de Configuración. Nunca incluye la contraseña. */
    public record VistaUsuario(Long id, String usuario, String nombreCompleto, Rol rol, boolean activo,
                               boolean debeCambiarPassword, boolean bloqueado, Instant creadoEn, int version) {
    }

    @Transactional(readOnly = true)
    public List<VistaUsuario> listar() {
        Instant ahora = clock.instant();
        return usuarios.findAllByOrderByActivoDescNombreCompletoAsc().stream().map(u -> vista(u, ahora)).toList();
    }

    @Transactional
    public VistaUsuario crear(String usuario, String nombreCompleto, Rol rol, String passwordTemporal) {
        String normalizado = Usuario.normalizar(usuario);
        politica.validar(passwordTemporal, normalizado);
        if (usuarios.findByUsuario(normalizado).isPresent()) {
            throw usuarioDuplicado();
        }
        Usuario nuevo;
        try {
            nuevo = usuarios.saveAndFlush(Usuario.conPasswordTemporal(normalizado, nombreCompleto,
                passwordEncoder.encode(passwordTemporal), rol, clock.instant(), propiedades.vigenciaPasswordTemporal()));
        } catch (DataIntegrityViolationException carrera) {
            throw usuarioDuplicado();
        }
        auditoria.registrar("USUARIO_CREADO", AutenticacionService.ENTIDAD, nuevo.getId(),
            Map.of("usuario", nuevo.getUsuario(), "rol", rol.name()));
        return vista(nuevo, clock.instant());
    }

    @Transactional
    public VistaUsuario actualizar(Long id, String nombreCompleto, Rol rol, boolean activo, int versionEsperada) {
        bloqueos.bloquearCambiosDeRoles();
        Usuario usuario = obtener(id);
        if (usuario.getVersion() != versionEsperada) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CONFLICTO_EDICION",
                "Otro administrador modificó este usuario; recargue.");
        }
        boolean esUnoMismo = id.equals(SesionActual.usuarioIdObligatorio());
        if (esUnoMismo && (!activo || rol != Rol.ADM)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "NO_PUEDE_MODIFICARSE",
                "No puede desactivarse ni quitarse el rol de administrador a sí mismo.");
        }
        boolean dejaDeSerAdminActivo = usuario.getRol() == Rol.ADM && usuario.isActivo()
            && (rol != Rol.ADM || !activo);
        if (dejaDeSerAdminActivo && usuarios.countByRolAndActivoTrue(Rol.ADM) <= 1) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "ULTIMO_ADMINISTRADOR",
                "Tiqueo necesita al menos un administrador activo.");
        }
        List<String> cambios = usuario.actualizar(nombreCompleto, rol, activo, clock.instant());
        if (!cambios.isEmpty()) {
            Map<String, Object> detalle = new LinkedHashMap<>();
            detalle.put("campos", cambios);
            if (cambios.contains("rol")) {
                detalle.put("rol", rol.name());
            }
            if (cambios.contains("activo")) {
                detalle.put("activo", activo);
            }
            auditoria.registrar("USUARIO_EDITADO", AutenticacionService.ENTIDAD, id, detalle);
        }
        return vista(usuario, clock.instant());
    }

    /** Contraseña temporal asignada por el administrador (RF-SEG-04); el usuario la cambia al entrar. */
    @Transactional
    public VistaUsuario restablecerPassword(Long id, String passwordTemporal) {
        Usuario usuario = obtener(id);
        politica.validar(passwordTemporal, usuario.getUsuario());
        usuario.restablecerPassword(passwordEncoder.encode(passwordTemporal), clock.instant(),
            propiedades.vigenciaPasswordTemporal());
        auditoria.registrar("PASSWORD_RESTABLECIDA", AutenticacionService.ENTIDAD, id, Map.of());
        return vista(usuario, clock.instant());
    }

    private Usuario obtener(Long id) {
        return usuarios.findById(id).orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND,
            "USUARIO_NO_ENCONTRADO", "El usuario no existe."));
    }

    private static ErrorNegocio usuarioDuplicado() {
        return new ErrorNegocio(HttpStatus.CONFLICT, "USUARIO_DUPLICADO", "Ya existe un usuario con ese nombre.");
    }

    private static VistaUsuario vista(Usuario u, Instant ahora) {
        return new VistaUsuario(u.getId(), u.getUsuario(), u.getNombreCompleto(), u.getRol(), u.isActivo(),
            u.isDebeCambiarPassword(), u.estaBloqueado(ahora), u.getCreadoEn(), u.getVersion());
    }
}
