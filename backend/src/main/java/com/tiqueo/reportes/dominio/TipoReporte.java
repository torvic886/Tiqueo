package com.tiqueo.reportes.dominio;

import static com.tiqueo.reportes.dominio.Columna.boleta;
import static com.tiqueo.reportes.dominio.Columna.cantidad;
import static com.tiqueo.reportes.dominio.Columna.fecha;
import static com.tiqueo.reportes.dominio.Columna.fechaHora;
import static com.tiqueo.reportes.dominio.Columna.texto;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Los ocho reportes (RF-REP-01 a 08). Las columnas van en el mismo orden que en su consulta. */
public enum TipoReporte {

    BOLETAS("boletas", "Boletas por rifa y premio", false,
        texto("Rifa", 24), texto("Premio", 20), boleta(), texto("Cédula", 13), texto("Participante", 28),
        fechaHora("Entregada"), texto("Operador", 20), texto("Estado", 10)),

    CLIENTES("clientes", "Boletas por cliente", false,
        texto("Cédula", 13), texto("Participante", 28), texto("Rifa", 24), texto("Premio", 20), boleta(),
        fechaHora("Entregada"), texto("Operador", 20), texto("Estado", 10)),

    CANTIDADES("cantidades", "Entregas por día y operador", false,
        fecha("Día"), texto("Rifa", 24), texto("Premio", 20), texto("Operador", 22), cantidad("Entregas"),
        cantidad("Boletas"), cantidad("Anuladas"), cantidad("Vigentes")),

    PARTICIPANTES("participantes", "Participantes y boletas por persona", false,
        cantidad("Puesto"), texto("Cédula", 13), texto("Participante", 32), cantidad("Entregas"),
        cantidad("Vigentes"), cantidad("Anuladas")),

    ANULADAS("anuladas", "Boletas anuladas", false,
        texto("Rifa", 22), texto("Premio", 18), boleta(), texto("Cédula", 13), texto("Participante", 26),
        fechaHora("Anulada"), texto("Anulada por", 20), texto("Motivo", 32)),

    IMPRESION("impresion", "Impresión y reimpresiones", false,
        texto("Rifa", 22), boleta(), texto("Participante", 26), texto("Tipo", 12), cantidad("Copia"),
        fechaHora("Solicitada"), texto("Solicitada por", 20), texto("Estado", 12), fechaHora("Terminada"),
        texto("Motivo o error", 28)),

    GANADORES("ganadores", "Ganadores", false,
        texto("Rifa", 24), texto("Premio", 22), boleta(), texto("Cédula", 13), texto("Ganador", 28),
        texto("Comprobación", 16), fechaHora("Registrado"), texto("Registrado por", 20)),

    IMPORTACIONES("importaciones", "Importaciones de Excel", true,
        fechaHora("Fecha"), texto("Archivo", 34), texto("Usuario", 22), cantidad("Filas"), cantidad("Creados"),
        cantidad("Actualizados"), cantidad("Omitidos"), cantidad("Con error"));

    private final String ruta;
    private final String titulo;
    private final boolean soloAdministrador;
    private final List<Columna> columnas;

    TipoReporte(String ruta, String titulo, boolean soloAdministrador, Columna... columnas) {
        this.ruta = ruta;
        this.titulo = titulo;
        this.soloAdministrador = soloAdministrador;
        this.columnas = List.of(columnas);
    }

    public static Optional<TipoReporte> deRuta(String ruta) {
        return Arrays.stream(values()).filter(t -> t.ruta.equals(ruta)).findFirst();
    }

    public String ruta() {
        return ruta;
    }

    public String titulo() {
        return titulo;
    }

    /** Las importaciones no son entregas de nadie: solo las ve quien puede importar. */
    public boolean soloAdministrador() {
        return soloAdministrador;
    }

    public List<Columna> columnas() {
        return columnas;
    }
}
