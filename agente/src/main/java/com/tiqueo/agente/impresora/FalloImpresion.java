package com.tiqueo.agente.impresora;

/** La boleta no se envió a la impresora. El mensaje se muestra al operador. */
public class FalloImpresion extends Exception {

    private static final long serialVersionUID = 1L;

    public FalloImpresion(String mensaje) {
        super(mensaje);
    }

    public FalloImpresion(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
