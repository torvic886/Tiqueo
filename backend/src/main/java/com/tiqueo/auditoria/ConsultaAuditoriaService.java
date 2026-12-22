package com.tiqueo.auditoria;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tiqueo.auditoria.ConsultaAuditoria.Filtros;
import com.tiqueo.auditoria.ConsultaAuditoria.Pagina;
import com.tiqueo.auditoria.infra.ConsultaAuditoriaJdbc;

/** Lectura de la auditoría. Escribirla es tarea de {@code compartido.AuditoriaService}. */
@Service
public class ConsultaAuditoriaService {

    private static final int MAXIMO_PAGINA = 100;

    private final ConsultaAuditoriaJdbc jdbc;

    ConsultaAuditoriaService(ConsultaAuditoriaJdbc jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Pagina buscar(Filtros filtros, int pagina, int tamano) {
        int limite = Math.clamp(tamano, 1, MAXIMO_PAGINA);
        int actual = Math.max(pagina, 0);
        return new Pagina(jdbc.buscar(filtros, limite, (long) actual * limite), jdbc.contar(filtros), actual, limite);
    }
}
