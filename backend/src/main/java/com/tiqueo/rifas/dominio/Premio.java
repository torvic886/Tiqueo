package com.tiqueo.rifas.dominio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Premio de una rifa (03_MODELO_DATOS §3.4). Un premio sin boletas se retira; nunca se borra. */
@Entity
@Table(name = "premios")
public class Premio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rifa_id", nullable = false, updatable = false)
    private Long rifaId;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 500)
    private String descripcion;

    @Column(nullable = false, updatable = false)
    private short orden;

    @Column(name = "retirado_en")
    private Instant retiradoEn;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Version
    @Column(nullable = false)
    private int version;

    protected Premio() {
    }

    public Premio(Long rifaId, DatosPremio datos, short orden, Instant ahora) {
        this.rifaId = rifaId;
        this.nombre = datos.nombre();
        this.descripcion = datos.descripcion();
        this.orden = orden;
        this.creadoEn = ahora;
        this.actualizadoEn = ahora;
    }

    /** @return los campos que cambiaron */
    public List<String> actualizar(DatosPremio datos, Instant ahora) {
        List<String> cambios = new ArrayList<>();
        if (!Objects.equals(nombre, datos.nombre())) {
            cambios.add("nombre");
        }
        if (!Objects.equals(descripcion, datos.descripcion())) {
            cambios.add("descripcion");
        }
        if (!cambios.isEmpty()) {
            nombre = datos.nombre();
            descripcion = datos.descripcion();
            actualizadoEn = ahora;
        }
        return cambios;
    }

    public void retirar(Instant ahora) {
        this.retiradoEn = ahora;
        this.actualizadoEn = ahora;
    }

    public boolean isRetirado() {
        return retiradoEn != null;
    }

    public Long getId() {
        return id;
    }

    public Long getRifaId() {
        return rifaId;
    }

    public String getNombre() {
        return nombre;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public short getOrden() {
        return orden;
    }

    public int getVersion() {
        return version;
    }
}
