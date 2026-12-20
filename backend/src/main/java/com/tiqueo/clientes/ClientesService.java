package com.tiqueo.clientes;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.clientes.ConsultaClientes.Ficha;
import com.tiqueo.clientes.ConsultaClientes.Filtro;
import com.tiqueo.clientes.ConsultaClientes.Orden;
import com.tiqueo.clientes.ConsultaClientes.Pagina;
import com.tiqueo.clientes.dominio.Cliente;
import com.tiqueo.clientes.dominio.DatosCliente;
import com.tiqueo.clientes.infra.ClienteRepository;
import com.tiqueo.clientes.infra.ClientesConsultaJdbc;
import com.tiqueo.compartido.AuditoriaService;
import com.tiqueo.compartido.SesionActual;
import com.tiqueo.compartido.error.ErrorNegocio;

/**
 * Clientes (RF-CLI-01 a 05, RN-CLI-01 a 05). API pública del módulo: otros módulos (Generar, importación)
 * usan este servicio, nunca el repositorio. Los permisos por rol los aplica el controlador (D-15).
 */
@Service
public class ClientesService {

    static final String ENTIDAD = "CLIENTE";
    private static final int TAMANO_MAXIMO = 100;
    private static final int PALABRAS_MAXIMAS = 5;

    private final ClienteRepository clientes;
    private final ClientesConsultaJdbc consultas;
    private final AuditoriaService auditoria;
    private final Clock clock;

    ClientesService(ClienteRepository clientes, ClientesConsultaJdbc consultas, AuditoriaService auditoria,
                    Clock clock) {
        this.clientes = clientes;
        this.consultas = consultas;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** Lista con búsqueda por cédula parcial, nombre o apellido, sin importar tildes (RF-CLI-02). */
    @Transactional(readOnly = true)
    public Pagina buscar(String texto, Filtro filtro, Orden orden, int pagina, int tamano) {
        int tamanoSeguro = Math.clamp(tamano, 1, TAMANO_MAXIMO);
        int paginaSegura = Math.max(0, pagina);
        List<String> palabras = palabras(texto);
        return new Pagina(
            consultas.buscar(palabras, filtro, orden, tamanoSeguro, (long) paginaSegura * tamanoSeguro),
            consultas.contar(palabras, filtro), paginaSegura, tamanoSeguro, consultas.contadores());
    }

    /** Búsqueda exacta por cédula para Generar (RF-GEN-02). Acepta la cédula con puntos o espacios. */
    @Transactional(readOnly = true)
    public Optional<Ficha> buscarPorCedula(String cedula) {
        String normalizada = DatosCliente.normalizarCedula(cedula);
        if (!DatosCliente.cedulaValida(normalizada)) {
            throw ErrorNegocio.validacion(Map.of("cedula", "La cédula debe tener de 4 a 10 dígitos."));
        }
        return clientes.findByCedula(normalizada).flatMap(c -> consultas.ficha(c.getId()));
    }

    @Transactional(readOnly = true)
    public Ficha ficha(Long id) {
        return consultas.ficha(id).orElseThrow(ClientesService::noEncontrado);
    }

    /** Registra un cliente nuevo (RF-CLI-01). La cédula duplicada devuelve el cliente existente en el error. */
    @Transactional
    public Ficha registrar(DatosCliente datosSinNormalizar, boolean autorizaDatos) {
        DatosCliente datos = validados(datosSinNormalizar);
        verificarCedulaLibre(datos.cedula(), null);
        Instant ahora = clock.instant();
        Cliente cliente;
        try {
            cliente = clientes.saveAndFlush(new Cliente(datos, autorizaDatos, SesionActual.usuarioIdObligatorio(),
                ahora));
        } catch (DataIntegrityViolationException carrera) {
            // Otro operador registró la misma cédula al mismo tiempo: la restricción UNIQUE la detuvo.
            // La transacción quedó anulada, así que no se consulta nada más; basta con buscar de nuevo.
            throw cedulaDuplicada(null);
        }
        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("autorizaDatos", autorizaDatos);
        auditoria.registrar("CLIENTE_CREADO", ENTIDAD, cliente.getId(), detalle);
        return ficha(cliente.getId());
    }

    /**
     * Edita los datos (RF-CLI-03, solo ADM). La auditoría guarda qué campos cambiaron y, si cambió la cédula,
     * el valor anterior y el nuevo.
     */
    @Transactional
    public Ficha actualizar(Long id, DatosCliente datosSinNormalizar, int versionEsperada) {
        DatosCliente datos = validados(datosSinNormalizar);
        Cliente cliente = obtener(id);
        verificarVersion(cliente, versionEsperada);
        String cedulaAnterior = cliente.getCedula();
        if (!cedulaAnterior.equals(datos.cedula())) {
            verificarCedulaLibre(datos.cedula(), id);
        }
        List<String> cambios = cliente.actualizar(datos, clock.instant());
        if (!cambios.isEmpty()) {
            try {
                clientes.flush();
            } catch (DataIntegrityViolationException carrera) {
                throw cedulaDuplicada(null);
            }
            Map<String, Object> detalle = new LinkedHashMap<>();
            detalle.put("campos", cambios);
            if (cambios.contains("cedula")) {
                detalle.put("cedulaAnterior", cedulaAnterior);
                detalle.put("cedulaNueva", datos.cedula());
            }
            auditoria.registrar("CLIENTE_EDITADO", ENTIDAD, id, detalle);
        }
        return fichaGuardada(id);
    }

    /** Activa o desactiva (RF-CLI-04). Un inactivo no recibe boletas (RN-CLI-03). */
    @Transactional
    public Ficha cambiarActivo(Long id, boolean activo) {
        Cliente cliente = obtener(id);
        if (cliente.cambiarActivo(activo, clock.instant())) {
            auditoria.registrar(activo ? "CLIENTE_ACTIVADO" : "CLIENTE_DESACTIVADO", ENTIDAD, id, Map.of());
        }
        return fichaGuardada(id);
    }

    /** Registra la autorización de tratamiento de datos (D-25, RN-CLI-05). */
    @Transactional
    public Ficha autorizarDatos(Long id) {
        Cliente cliente = obtener(id);
        if (cliente.autorizarDatos(clock.instant())) {
            auditoria.registrar("CLIENTE_AUTORIZA_DATOS", ENTIDAD, id, Map.of());
        }
        return fichaGuardada(id);
    }

    /** La ficha se lee con SQL: antes hay que escribir en la base los cambios pendientes de JPA. */
    private Ficha fichaGuardada(Long id) {
        clientes.flush();
        return ficha(id);
    }

    private static DatosCliente validados(DatosCliente datos) {
        DatosCliente normalizados = DatosCliente.normalizar(datos.cedula(), datos.nombres(), datos.apellidos(),
            datos.telefono());
        Map<String, String> errores = normalizados.errores();
        if (!errores.isEmpty()) {
            throw ErrorNegocio.validacion(errores);
        }
        return normalizados;
    }

    private void verificarCedulaLibre(String cedula, Long idPropio) {
        clientes.findByCedula(cedula)
            .filter(existente -> !existente.getId().equals(idPropio))
            .ifPresent(existente -> {
                throw cedulaDuplicada(existente.getId());
            });
    }

    private static void verificarVersion(Cliente cliente, int versionEsperada) {
        if (cliente.getVersion() != versionEsperada) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CONFLICTO_EDICION",
                "Otro usuario modificó este cliente; recargue.");
        }
    }

    private Cliente obtener(Long id) {
        return clientes.findById(id).orElseThrow(ClientesService::noEncontrado);
    }

    private static ErrorNegocio noEncontrado() {
        return new ErrorNegocio(HttpStatus.NOT_FOUND, "CLIENTE_NO_ENCONTRADO", "El cliente no existe.");
    }

    private static ErrorNegocio cedulaDuplicada(Long clienteId) {
        Map<String, Object> datos = new LinkedHashMap<>();
        if (clienteId != null) {
            datos.put("clienteId", clienteId);
        }
        return new ErrorNegocio(HttpStatus.CONFLICT, "CEDULA_DUPLICADA",
            "Ya existe un cliente con esa cédula.", datos);
    }

    /** Palabras de la búsqueda; la cédula escrita con puntos ("1.098.765") cuenta como una sola palabra. */
    static List<String> palabras(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return Arrays.stream(texto.strip().split("\\s+"))
            .map(p -> p.matches("[0-9.\\-]+") ? p.replaceAll("[.\\-]", "") : p)
            .filter(p -> !p.isEmpty())
            .limit(PALABRAS_MAXIMAS)
            .toList();
    }
}
