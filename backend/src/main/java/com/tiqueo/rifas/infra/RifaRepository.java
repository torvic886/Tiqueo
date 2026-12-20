package com.tiqueo.rifas.infra;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.tiqueo.rifas.dominio.EstadoRifa;
import com.tiqueo.rifas.dominio.Rifa;

import jakarta.persistence.LockModeType;

public interface RifaRepository extends JpaRepository<Rifa, Long> {

    List<Rifa> findAllByOrderByFechaSorteoDescIdDesc();

    List<Rifa> findByEstadoInOrderByFechaSorteoAscIdAsc(Collection<EstadoRifa> estados);

    /** Bloquea la fila de la rifa hasta el final de la transacción (numeración de premios). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Rifa r where r.id = :id")
    Optional<Rifa> bloquear(Long id);
}
