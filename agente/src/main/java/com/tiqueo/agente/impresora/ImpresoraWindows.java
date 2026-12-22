package com.tiqueo.agente.impresora;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import javax.print.DocFlavor;
import javax.print.PrintException;
import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import javax.print.SimpleDoc;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.PrintRequestAttributeSet;
import javax.print.attribute.standard.JobName;
import javax.print.attribute.standard.PrinterIsAcceptingJobs;
import javax.print.attribute.standard.PrinterState;
import javax.print.attribute.standard.PrinterStateReason;
import javax.print.attribute.standard.PrinterStateReasons;

import com.tiqueo.agente.Trabajo;

/**
 * Impresora instalada en Windows (D-08). Los bytes ESC/POS pasan sin cambios por la cola de Windows. Por USB no se
 * puede confirmar que el papel salió: eso lo pregunta la pantalla (D-16). Lo que Windows informa sobre papel y tapa
 * depende del controlador y se confirma en la prueba F1.
 */
public final class ImpresoraWindows implements Impresora {

    @Override
    public List<String> disponibles() {
        return Arrays.stream(PrintServiceLookup.lookupPrintServices(null, null)).map(PrintService::getName)
            .sorted().toList();
    }

    @Override
    public String problema(String nombre) {
        Optional<PrintService> servicio = buscar(nombre);
        if (servicio.isEmpty()) {
            return "La impresora \"" + nombre + "\" no está instalada en Windows.";
        }
        PrintService s = servicio.get();
        PrinterStateReasons razones = s.getAttribute(PrinterStateReasons.class);
        Set<PrinterStateReason> causas = razones == null ? Set.of() : razones.keySet();
        if (causas.contains(PrinterStateReason.MEDIA_EMPTY) || causas.contains(PrinterStateReason.MEDIA_NEEDED)) {
            return "La impresora no tiene papel.";
        }
        if (causas.contains(PrinterStateReason.COVER_OPEN) || causas.contains(PrinterStateReason.DOOR_OPEN)) {
            return "La tapa de la impresora está abierta.";
        }
        if (causas.contains(PrinterStateReason.MEDIA_JAM)) {
            return "Hay papel atascado en la impresora.";
        }
        if (causas.contains(PrinterStateReason.PAUSED)) {
            return "La impresora está en pausa en Windows.";
        }
        if (causas.contains(PrinterStateReason.SHUTDOWN)
            || PrinterIsAcceptingJobs.NOT_ACCEPTING_JOBS.equals(s.getAttribute(PrinterIsAcceptingJobs.class))
            || PrinterState.STOPPED.equals(s.getAttribute(PrinterState.class))) {
            return "La impresora no responde. Revise que esté encendida y conectada.";
        }
        return null;
    }

    @Override
    public void imprimir(String nombre, Trabajo trabajo, byte[] boleta) throws FalloImpresion {
        PrintService servicio = buscar(nombre).orElseThrow(() ->
            new FalloImpresion("La impresora \"" + nombre + "\" no está instalada en Windows."));
        PrintRequestAttributeSet atributos = new HashPrintRequestAttributeSet();
        atributos.add(new JobName("Tiqueo " + trabajo.numero(), null));
        try {
            servicio.createPrintJob().print(
                new SimpleDoc(boleta, DocFlavor.BYTE_ARRAY.AUTOSENSE, null), atributos);
        } catch (PrintException e) {
            throw new FalloImpresion("Windows no aceptó la boleta. Revise la impresora.", e);
        }
    }

    private static Optional<PrintService> buscar(String nombre) {
        return Arrays.stream(PrintServiceLookup.lookupPrintServices(null, null))
            .filter(s -> s.getName().equals(nombre)).findFirst();
    }
}
