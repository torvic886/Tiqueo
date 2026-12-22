package com.tiqueo.sorteo.dominio;

/** Resultado de revisar una boleta sacada de la urna o escaneada para verificarla (RF-GAN-03 a 05). */
public enum Motivo {
    VALIDA(""),
    NO_ES_TIQUEO("Código ajeno a Tiqueo"),
    FIRMA_INVALIDA("Firma inválida"),
    NO_EXISTE("No existe"),
    OTRA_RIFA("Es de otra rifa"),
    ANULADA("Anulada"),
    COPIA_SUPERADA("Copia superada"),
    OTRO_PREMIO("Premio distinto");

    private final String etiqueta;

    Motivo(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto corto para el registro del sorteo y el acta. */
    public String etiqueta() {
        return etiqueta;
    }

    /** Etiqueta de un motivo guardado en la auditoría; si no se reconoce, el texto original. */
    public static String etiquetaDe(String nombre) {
        for (Motivo m : values()) {
            if (m.name().equals(nombre)) {
                return m.etiqueta;
            }
        }
        return nombre == null ? "" : nombre;
    }
}
