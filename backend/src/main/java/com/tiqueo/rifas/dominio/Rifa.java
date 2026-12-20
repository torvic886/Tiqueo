package com.tiqueo.rifas.dominio;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Rifa promocional (03_MODELO_DATOS §3.3). No se borra: se cancela (RNF-15). */
@Entity
@Table(name = "rifas")
public class Rifa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 1000)
    private String descripcion;

    @Column(name = "fecha_sorteo", nullable = false)
    private LocalDate fechaSorteo;

    @Column(length = 120)
    private String autorizacion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EstadoRifa estado = EstadoRifa.BORRADOR;

    /** Lo escribe solo la entrega de boletas (F5) con SQL; JPA nunca lo sobrescribe. */
    @Column(name = "ultimo_numero", nullable = false, insertable = false, updatable = false)
    private long ultimoNumero;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "creado_por", nullable = false, updatable = false)
    private Long creadoPor;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Version
    @Column(nullable = false)
    private int version;

    protected Rifa() {
    }

    public Rifa(DatosRifa datos, Long creadoPor, Instant ahora) {
        aplicar(datos);
        this.creadoPor = creadoPor;
        this.creadoEn = ahora;
        this.actualizadoEn = ahora;
    }

    /** Aplica los datos y devuelve los campos que cambiaron. */
    public List<String> actualizar(DatosRifa datos, Instant ahora) {
        List<String> cambios = new ArrayList<>();
        if (!Objects.equals(nombre, datos.nombre())) {
            cambios.add("nombre");
        }
        if (!Objects.equals(descripcion, datos.descripcion())) {
            cambios.add("descripcion");
        }
        if (!Objects.equals(fechaSorteo, datos.fechaSorteo())) {
            cambios.add("fechaSorteo");
        }
        if (!Objects.equals(autorizacion, datos.autorizacion())) {
            cambios.add("autorizacion");
        }
        if (!cambios.isEmpty()) {
            aplicar(datos);
            actualizadoEn = ahora;
        }
        return cambios;
    }

    public void cambiarEstado(EstadoRifa nuevo, Instant ahora) {
        this.estado = nuevo;
        this.actualizadoEn = ahora;
    }

    /** Ya se entregaron boletas de esta rifa (D-24). */
    public boolean tieneBoletas() {
        return ultimoNumero > 0;
    }

    private void aplicar(DatosRifa datos) {
        this.nombre = datos.nombre();
        this.descripcion = datos.descripcion();
        this.fechaSorteo = datos.fechaSorteo();
        this.autorizacion = datos.autorizacion();
    }

    public Long getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public LocalDate getFechaSorteo() {
        return fechaSorteo;
    }

    public String getAutorizacion() {
        return autorizacion;
    }

    public EstadoRifa getEstado() {
        return estado;
    }

    public long getUltimoNumero() {
        return ultimoNumero;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public Instant getActualizadoEn() {
        return actualizadoEn;
    }

    public int getVersion() {
        return version;
    }
}
