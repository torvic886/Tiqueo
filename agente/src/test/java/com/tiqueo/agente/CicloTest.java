package com.tiqueo.agente;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.tiqueo.agente.Diario.Momento;
import com.tiqueo.agente.boleta.Plantilla;
import com.tiqueo.agente.impresora.FalloImpresion;
import com.tiqueo.agente.impresora.Impresora;

/** C-09 y fallos de la impresora, con Tiqueo y la impresora simulados. */
class CicloTest {

    @TempDir
    private Path carpeta;
    private final TiqueoFalso tiqueo = new TiqueoFalso();
    private final ImpresoraFalsa impresora = new ImpresoraFalsa();
    private Ciclo ciclo;

    @BeforeEach
    void arrancar() throws IOException {
        ciclo = new Ciclo(tiqueo, impresora, new Plantilla(false), new Diario(carpeta), Clock.systemUTC(), "prueba");
    }

    @Test
    void imprimeEnOrdenEInforma() throws Exception {
        encolar(1, 2);
        assertTrue(ciclo.paso());
        assertTrue(ciclo.paso());
        assertFalse(ciclo.paso());
        assertEquals(List.of(1L, 2L), impresora.impresas);
        assertNull(tiqueo.resultados.get(1L));
        assertTrue(tiqueo.resultados.containsKey(2L));
    }

    @Test
    void siNoLograAvisarNoVuelveAImprimirAunqueSeReinicie() throws Exception {
        encolar(1, 2);
        tiqueo.caido = true;
        tiqueo.latidosPermitidos = 1;
        tiqueo.tomarPermitidos = 1;
        assertThrows(IOException.class, ciclo::paso);
        assertEquals(List.of(1L), impresora.impresas);

        arrancar();
        tiqueo.caido = false;
        assertTrue(ciclo.paso());
        assertTrue(tiqueo.resultados.containsKey(1L));
        assertNull(tiqueo.resultados.get(1L));
        assertEquals(List.of(1L), impresora.impresas);
        ciclo.paso();
        assertEquals(List.of(1L, 2L), impresora.impresas);
    }

    @Test
    void siSeDetuvoAMitadPideRevisarElPapelEnLugarDeRepetir() throws Exception {
        new Diario(carpeta).anotar(7, Momento.IMPRIMIENDO);
        ciclo.paso();
        assertTrue(tiqueo.resultados.get(7L).contains("Revise si el papel salió"));
        assertEquals(List.of(), impresora.impresas);
    }

    @Test
    void sinPapelNoTomaBoletasYSigueCuandoSeArregla() throws Exception {
        encolar(1);
        impresora.problema = "Sin papel";
        assertFalse(ciclo.paso());
        assertEquals("Sin papel", tiqueo.ultimo.problema());
        assertEquals(1, tiqueo.cola.size());
        impresora.problema = null;
        assertTrue(ciclo.paso());
        assertNull(tiqueo.ultimo.problema());
        assertEquals(List.of(1L), impresora.impresas);
    }

    @Test
    void siFallaAlEnviarInformaYContinua() throws Exception {
        encolar(1, 2);
        impresora.falla = "Se atascó";
        ciclo.paso();
        assertEquals("Se atascó", tiqueo.resultados.get(1L));
        impresora.falla = null;
        ciclo.paso();
        assertEquals(List.of(2L), impresora.impresas);
    }

    @Test
    void sinImpresoraElegidaEspera() throws Exception {
        encolar(1);
        tiqueo.elegida = "";
        assertFalse(ciclo.paso());
        assertEquals(List.of("XP-N160II"), tiqueo.ultimo.impresoras());
        assertEquals(1, tiqueo.cola.size());
    }

    private void encolar(long... ids) {
        for (long id : ids) {
            tiqueo.cola.add(Ejemplos.trabajo(id, "ORIGINAL", 1));
        }
    }

    private static final class ImpresoraFalsa implements Impresora {
        private final List<Long> impresas = new ArrayList<>();
        private String problema;
        private String falla;

        @Override
        public List<String> disponibles() {
            return List.of("XP-N160II");
        }

        @Override
        public String problema(String nombre) {
            return problema;
        }

        @Override
        public void imprimir(String nombre, Trabajo trabajo, byte[] boleta) throws FalloImpresion {
            if (falla != null) {
                throw new FalloImpresion(falla);
            }
            impresas.add(trabajo.trabajoId());
        }
    }

    private static final class TiqueoFalso implements Tiqueo {
        private final Deque<Trabajo> cola = new ArrayDeque<>();
        private final Map<Long, String> resultados = new LinkedHashMap<>();
        private Latido ultimo;
        private String elegida = "XP-N160II";
        private boolean caido;
        private int latidosPermitidos;
        private int tomarPermitidos;

        @Override
        public String latido(Latido latido) throws IOException {
            if (caido && latidosPermitidos-- <= 0) {
                throw new IOException("caído");
            }
            ultimo = latido;
            return elegida;
        }

        @Override
        public Optional<Trabajo> tomar() throws IOException {
            if (caido && tomarPermitidos-- <= 0) {
                throw new IOException("caído");
            }
            return Optional.ofNullable(cola.poll());
        }

        @Override
        public void resultado(long trabajoId, String error) throws IOException {
            if (caido) {
                throw new IOException("caído");
            }
            resultados.put(trabajoId, error);
        }

        @Override
        public Optional<byte[]> logo() {
            return Optional.empty();
        }
    }
}
