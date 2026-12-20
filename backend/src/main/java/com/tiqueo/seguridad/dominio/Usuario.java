package com.tiqueo.seguridad.dominio;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Usuario de Tiqueo (03_MODELO_DATOS §3.1). Ningún usuario se borra: se desactiva (RF-SEG-03). */
@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String usuario;

    @Column(name = "nombre_completo", nullable = false, length = 120)
    private String nombreCompleto;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private Rol rol;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "debe_cambiar_password", nullable = false)
    private boolean debeCambiarPassword;

    @Column(name = "intentos_fallidos", nullable = false)
    private short intentosFallidos;

    @Column(name = "bloqueado_hasta")
    private Instant bloqueadoHasta;

    /** Vencimiento de la contraseña temporal; {@code null} si no hay contraseña temporal (V3, D-42). */
    @Column(name = "password_temporal_vence_en")
    private Instant passwordTemporalVenceEn;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Version
    @Column(nullable = false)
    private int version;

    protected Usuario() {
    }

    public Usuario(String usuario, String nombreCompleto, String passwordHash, Rol rol, Instant ahora) {
        this.usuario = normalizar(usuario);
        this.nombreCompleto = nombreCompleto.strip();
        this.passwordHash = passwordHash;
        this.rol = rol;
        this.creadoEn = ahora;
        this.actualizadoEn = ahora;
    }

    /**
     * Usuario creado por un administrador (RF-SEG-03): debe cambiar la contraseña temporal al entrar.
     */
    public static Usuario conPasswordTemporal(String usuario, String nombreCompleto, String passwordHash, Rol rol,
                                              Instant ahora, Duration vigencia) {
        Usuario nuevo = new Usuario(usuario, nombreCompleto, passwordHash, rol, ahora);
        nuevo.debeCambiarPassword = true;
        nuevo.passwordTemporalVenceEn = ahora.plus(vigencia);
        return nuevo;
    }

    /** {@code false} si la contraseña es temporal y ya venció o ya se usó para entrar (D-42). */
    public boolean passwordTemporalVigente(Instant ahora) {
        return !debeCambiarPassword || (passwordTemporalVenceEn != null && ahora.isBefore(passwordTemporalVenceEn));
    }

    /** La contraseña temporal sirve para un solo ingreso: al usarla queda vencida (D-42). */
    public void consumirPasswordTemporal(Instant ahora) {
        if (debeCambiarPassword) {
            passwordTemporalVenceEn = ahora;
            actualizadoEn = ahora;
        }
    }

    /** Los nombres de usuario se guardan en minúsculas y sin espacios (CHECK de V1). */
    public static String normalizar(String usuario) {
        return usuario == null ? "" : usuario.strip().toLowerCase(java.util.Locale.ROOT);
    }

    public boolean estaBloqueado(Instant ahora) {
        return bloqueadoHasta != null && ahora.isBefore(bloqueadoHasta);
    }

    /** Minutos que faltan para desbloquear (redondeo hacia arriba), o 0 si no está bloqueado. */
    public long minutosDeBloqueoRestantes(Instant ahora) {
        if (!estaBloqueado(ahora)) {
            return 0;
        }
        long segundos = Duration.between(ahora, bloqueadoHasta).toSeconds();
        return Math.max(1, (segundos + 59) / 60);
    }

    /**
     * Cuenta un intento fallido. Al llegar al máximo bloquea durante {@code duracion} y reinicia la cuenta.
     *
     * @return {@code true} si este fallo provocó el bloqueo
     */
    public boolean registrarIntentoFallido(Instant ahora, int intentosMaximos, Duration duracion) {
        intentosFallidos++;
        actualizadoEn = ahora;
        if (intentosFallidos >= intentosMaximos) {
            intentosFallidos = 0;
            bloqueadoHasta = ahora.plus(duracion);
            return true;
        }
        return false;
    }

    public void registrarIngresoCorrecto(Instant ahora) {
        if (intentosFallidos != 0 || bloqueadoHasta != null) {
            intentosFallidos = 0;
            bloqueadoHasta = null;
            actualizadoEn = ahora;
        }
    }

    public void cambiarPassword(String nuevoHash, Instant ahora) {
        this.passwordHash = nuevoHash;
        this.debeCambiarPassword = false;
        this.passwordTemporalVenceEn = null;
        this.actualizadoEn = ahora;
    }

    /** Cambia nombre, rol y estado (RF-SEG-03). @return los campos que cambiaron */
    public java.util.List<String> actualizar(String nuevoNombre, Rol nuevoRol, boolean nuevoActivo, Instant ahora) {
        java.util.List<String> cambios = new java.util.ArrayList<>();
        String nombre = nuevoNombre.strip();
        if (!nombreCompleto.equals(nombre)) {
            nombreCompleto = nombre;
            cambios.add("nombreCompleto");
        }
        if (rol != nuevoRol) {
            rol = nuevoRol;
            cambios.add("rol");
        }
        if (activo != nuevoActivo) {
            activo = nuevoActivo;
            cambios.add("activo");
        }
        if (!cambios.isEmpty()) {
            actualizadoEn = ahora;
        }
        return cambios;
    }

    /**
     * El administrador asigna una contraseña temporal (RF-SEG-04): el usuario debe cambiarla al entrar y se
     * levanta cualquier bloqueo por intentos fallidos.
     */
    public void restablecerPassword(String nuevoHash, Instant ahora, Duration vigencia) {
        this.passwordHash = nuevoHash;
        this.debeCambiarPassword = true;
        this.passwordTemporalVenceEn = ahora.plus(vigencia);
        this.intentosFallidos = 0;
        this.bloqueadoHasta = null;
        this.actualizadoEn = ahora;
    }

    public int intentosRestantes(int intentosMaximos) {
        return Math.max(0, intentosMaximos - intentosFallidos);
    }

    public Long getId() {
        return id;
    }

    public String getUsuario() {
        return usuario;
    }

    public String getNombreCompleto() {
        return nombreCompleto;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Rol getRol() {
        return rol;
    }

    public boolean isActivo() {
        return activo;
    }

    public boolean isDebeCambiarPassword() {
        return debeCambiarPassword;
    }

    public Instant getBloqueadoHasta() {
        return bloqueadoHasta;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public int getVersion() {
        return version;
    }
}
