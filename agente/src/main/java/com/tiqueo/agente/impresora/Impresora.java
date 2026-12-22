package com.tiqueo.agente.impresora;

import java.util.List;

import com.tiqueo.agente.Trabajo;

/** Destino de las boletas: la impresora de Windows o la simulación. */
public interface Impresora {

    /** Nombres de las impresoras instaladas. */
    List<String> disponibles();

    /** Por qué no se puede imprimir ahora, en palabras para el operador; {@code null} si está lista. */
    String problema(String nombre);

    /** Envía una boleta. Al volver sin error, la boleta está en la cola de Windows. */
    void imprimir(String nombre, Trabajo trabajo, byte[] boleta) throws FalloImpresion;

    /** En simulación no hace falta elegir la impresora. */
    default boolean simulada() {
        return false;
    }
}
