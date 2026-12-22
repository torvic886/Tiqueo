package com.tiqueo.agente;

import java.time.Instant;
import java.time.LocalDate;

/** Trabajos ficticios. */
public final class Ejemplos {

    public static final String QR = "TQ1|r=12|n=101|c=1098765432|nm=JOSE MUNOZ PENA|cp=1|k=3|s=Xb4q9JfK2mVt0aLwQe7RzA";

    private Ejemplos() {
    }

    public static Trabajo trabajo(long id, String tipo, int copia) {
        return new Trabajo(id, tipo, copia, "Tiqueo · Rifas", "Rifa Navideña 2026", "Televisor 55\" Ñandú", "000101",
            "José Muñoz Peña", "1098765432", LocalDate.of(2027, 1, 30), Instant.parse("2026-12-19T19:32:10Z"),
            "Res. 123 de 2026", "¡Gracias por participar!", QR, null);
    }
}
