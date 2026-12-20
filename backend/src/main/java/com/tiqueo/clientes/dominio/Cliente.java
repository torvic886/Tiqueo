package com.tiqueo.clientes.dominio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Participante de las rifas (03_MODELO_DATOS §3.2). Ningún cliente se borra: se desactiva (RN-CLI-04).
 * El usuario que lo registró y la importación de origen se guardan por identificador (otros módulos).
 */
@Entity
@Table(name = "clientes")
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10)
    private String cedula;

    @Column(nullable = false, length = 80)
    private String nombres;

    @Column(nullable = false, length = 80)
    private String apellidos;

    @Column(nullable = false, length = 10)
    private String telefono;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "autoriza_datos_en")
    private Instant autorizaDatosEn;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "creado_por", nullable = false, updatable = false)
    private Long creadoPor;

    @Column(name = "importacion_id", updatable = false)
    private Long importacionId;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Version
    @Column(nullable = false)
    private int version;

    protected Cliente() {
    }

    /** Registro manual (RF-CLI-01). {@code autorizaDatos}: marcó la casilla de tratamiento de datos (D-25). */
    public Cliente(DatosCliente datos, boolean autorizaDatos, Long creadoPor, Instant ahora) {
        aplicar(datos);
        this.creadoPor = creadoPor;
        this.creadoEn = ahora;
        this.actualizadoEn = ahora;
        if (autorizaDatos) {
            this.autorizaDatosEn = ahora;
        }
    }

    /**
     * Cambia los datos (RF-CLI-03).
     *
     * @return los nombres de los campos que cambiaron, en el orden del formulario
     */
    public List<String> actualizar(DatosCliente datos, Instant ahora) {
        List<String> cambios = new ArrayList<>();
        if (!cedula.equals(datos.cedula())) {
            cambios.add("cedula");
        }
        if (!nombres.equals(datos.nombres())) {
            cambios.add("nombres");
        }
        if (!apellidos.equals(datos.apellidos())) {
            cambios.add("apellidos");
        }
        if (!telefono.equals(datos.telefono())) {
            cambios.add("telefono");
        }
        if (!cambios.isEmpty()) {
            aplicar(datos);
            actualizadoEn = ahora;
        }
        return cambios;
    }

    /** @return {@code true} si cambió de estado */
    public boolean cambiarActivo(boolean nuevo, Instant ahora) {
        if (activo == nuevo) {
            return false;
        }
        activo = nuevo;
        actualizadoEn = ahora;
        return true;
    }

    /** Registra la autorización de tratamiento de datos (RN-CLI-05). @return {@code true} si no la tenía */
    public boolean autorizarDatos(Instant ahora) {
        if (autorizaDatosEn != null) {
            return false;
        }
        autorizaDatosEn = ahora;
        actualizadoEn = ahora;
        return true;
    }

    private void aplicar(DatosCliente datos) {
        this.cedula = datos.cedula();
        this.nombres = datos.nombres();
        this.apellidos = datos.apellidos();
        this.telefono = datos.telefono();
    }

    public Long getId() {
        return id;
    }

    public String getCedula() {
        return cedula;
    }

    public String getNombres() {
        return nombres;
    }

    public String getApellidos() {
        return apellidos;
    }

    public String getTelefono() {
        return telefono;
    }

    public boolean isActivo() {
        return activo;
    }

    public Instant getAutorizaDatosEn() {
        return autorizaDatosEn;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public Long getCreadoPor() {
        return creadoPor;
    }

    public Long getImportacionId() {
        return importacionId;
    }

    public Instant getActualizadoEn() {
        return actualizadoEn;
    }

    public int getVersion() {
        return version;
    }
}
