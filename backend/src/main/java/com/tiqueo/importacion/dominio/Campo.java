package com.tiqueo.importacion.dominio;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/** Campos de Tiqueo que se pueden leer de un Excel, con los títulos de columna que los identifican (RF-IMP-02). */
public enum Campo {

    CEDULA("cedula", "Cédula", true, List.of("cedula", "cc", "c c", "documento", "identificacion", "nit", "dni", "id")),
    /** Alternativa a {@link #NOMBRES} y {@link #APELLIDOS}: el archivo trae todo en una columna. */
    NOMBRE_COMPLETO("nombreCompleto", "Nombre completo", false, List.of("nombre completo", "nombres completos",
        "nombre y apellido", "nombre y apellidos", "nombres y apellidos")),
    NOMBRES("nombres", "Nombres", true, List.of("nombres", "nombre")),
    APELLIDOS("apellidos", "Apellidos", true, List.of("apellidos", "apellido")),
    TELEFONO("telefono", "Teléfono", true, List.of("telefono", "celular", "movil", "tel", "cel", "whatsapp")),
    AUTORIZACION("autorizacion", "Autorización de datos", false,
        List.of("autorizacion", "autoriza", "autorizo", "habeas data", "tratamiento de datos"));

    private final String clave;
    private final String etiqueta;
    private final boolean obligatorio;
    private final List<String> titulos;

    Campo(String clave, String etiqueta, boolean obligatorio, List<String> titulos) {
        this.clave = clave;
        this.etiqueta = etiqueta;
        this.obligatorio = obligatorio;
        this.titulos = titulos;
    }

    public String clave() {
        return clave;
    }

    public String etiqueta() {
        return etiqueta;
    }

    public boolean obligatorio() {
        return obligatorio;
    }

    /** 2: el título es exactamente uno de los conocidos; 1: contiene uno como palabra; 0: no se parece. */
    public int parecido(String titulo) {
        String normal = normalizar(titulo);
        if (titulos.contains(normal)) {
            return 2;
        }
        String conBordes = " " + normal + " ";
        return titulos.stream().anyMatch(t -> conBordes.contains(" " + t + " ")) ? 1 : 0;
    }

    /** Minúsculas, sin tildes ni signos: "N.º de Cédula" → "n o de cedula". */
    public static String normalizar(String texto) {
        return Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFKD).replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").strip();
    }
}
