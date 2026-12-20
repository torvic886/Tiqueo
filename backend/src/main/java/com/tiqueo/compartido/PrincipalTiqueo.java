package com.tiqueo.compartido;

/**
 * Lo mínimo que cualquier módulo necesita saber del usuario en sesión.
 * Lo implementa el principal del módulo de seguridad; así {@code compartido} no depende de él.
 */
public interface PrincipalTiqueo {

    Long usuarioId();
}
