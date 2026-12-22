package com.tiqueo.configuracion;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.error.ErrorNegocio;
import com.tiqueo.configuracion.dominio.LogoMonocromo;
import com.tiqueo.configuracion.infra.ConfiguracionJdbc;

/** Ajustes generales, textos y logo de la boleta (RF-CFG-01, RF-BOL-04). */
@Service
public class ConfiguracionService {

    private static final String NOMBRE = "nombre_visible";
    private static final String MENSAJE = "mensaje_agradecimiento";
    private static final String CONFIRMAR = "confirmar_cantidad_mayor_a";
    private static final int CONFIRMAR_POR_DEFECTO = 20;
    private static final int MAXIMO_NOMBRE = 40;
    private static final int MAXIMO_MENSAJE = 120;
    /** Tope de boletas por entrega (D-44): confirmar por encima de él no tendría efecto. */
    private static final int MAXIMO_CONFIRMAR = 1000;

    private final ConfiguracionJdbc configuracion;
    private final AuditoriaService auditoria;

    ConfiguracionService(ConfiguracionJdbc configuracion, AuditoriaService auditoria) {
        this.configuracion = configuracion;
        this.auditoria = auditoria;
    }

    /** Cambios pedidos; {@code null} deja el valor como está. */
    public record Cambios(String nombreVisible, String mensajeAgradecimiento, Integer confirmarCantidadMayorA) {
    }

    @Transactional(readOnly = true)
    public Ajustes ajustes() {
        Map<String, String> textos = configuracion.textos();
        return new Ajustes(textos.getOrDefault(NOMBRE, "Tiqueo"), textos.getOrDefault(MENSAJE, ""),
            Integer.parseInt(textos.getOrDefault(CONFIRMAR, String.valueOf(CONFIRMAR_POR_DEFECTO))),
            configuracion.fechaLogo().orElse(null));
    }

    @Transactional
    public Ajustes guardar(Cambios cambios) {
        Ajustes actuales = ajustes();
        String nombre = cambios.nombreVisible() == null ? actuales.nombreVisible() : limpiar(cambios.nombreVisible());
        String mensaje = cambios.mensajeAgradecimiento() == null ? actuales.mensajeAgradecimiento()
            : limpiar(cambios.mensajeAgradecimiento());
        int confirmar = cambios.confirmarCantidadMayorA() == null ? actuales.confirmarCantidadMayorA()
            : cambios.confirmarCantidadMayorA();
        validar(nombre, mensaje, confirmar);

        Map<String, Object> antes = new LinkedHashMap<>();
        Map<String, Object> despues = new LinkedHashMap<>();
        cambiar(NOMBRE, "nombreVisible", actuales.nombreVisible(), nombre, antes, despues);
        cambiar(MENSAJE, "mensajeAgradecimiento", actuales.mensajeAgradecimiento(), mensaje, antes, despues);
        cambiar(CONFIRMAR, "confirmarCantidadMayorA", actuales.confirmarCantidadMayorA(), confirmar, antes, despues);
        if (!despues.isEmpty()) {
            auditoria.registrar("CONFIGURACION_EDITADA", "CONFIGURACION", null,
                Map.of("antes", antes, "despues", despues));
        }
        return ajustes();
    }

    /** Logo en blanco y negro, listo para imprimir. */
    @Transactional(readOnly = true)
    public Optional<byte[]> logo() {
        return configuracion.logo();
    }

    @Transactional
    public Ajustes cambiarLogo(byte[] imagen) {
        configuracion.guardarLogo(LogoMonocromo.convertir(imagen), SesionActual.usuarioIdObligatorio());
        auditoria.registrar("LOGO_CAMBIADO", "CONFIGURACION", null, Map.of());
        return ajustes();
    }

    @Transactional
    public Ajustes quitarLogo() {
        if (configuracion.logo().isPresent()) {
            configuracion.guardarLogo(null, SesionActual.usuarioIdObligatorio());
            auditoria.registrar("LOGO_RETIRADO", "CONFIGURACION", null, Map.of());
        }
        return ajustes();
    }

    private void cambiar(String clave, String campo, Object antes, Object despues, Map<String, Object> todosAntes,
                         Map<String, Object> todosDespues) {
        if (!antes.equals(despues)) {
            configuracion.guardarTexto(clave, despues.toString(), SesionActual.usuarioIdObligatorio());
            todosAntes.put(campo, antes);
            todosDespues.put(campo, despues);
        }
    }

    private static void validar(String nombre, String mensaje, int confirmar) {
        Map<String, String> errores = new LinkedHashMap<>();
        if (nombre.isEmpty() || nombre.length() > MAXIMO_NOMBRE) {
            errores.put("nombreVisible", "Escriba un nombre de hasta " + MAXIMO_NOMBRE + " caracteres.");
        }
        if (mensaje.length() > MAXIMO_MENSAJE) {
            errores.put("mensajeAgradecimiento", "El mensaje admite hasta " + MAXIMO_MENSAJE + " caracteres.");
        }
        if (confirmar < 1 || confirmar > MAXIMO_CONFIRMAR) {
            errores.put("confirmarCantidadMayorA", "Escriba un número entre 1 y " + MAXIMO_CONFIRMAR + ".");
        }
        if (!errores.isEmpty()) {
            throw ErrorNegocio.validacion(errores);
        }
    }

    /** Una sola línea y sin espacios repetidos: así sale en el papel. */
    private static String limpiar(String texto) {
        return texto.replaceAll("[\\s\\p{Cntrl}]+", " ").strip();
    }
}
