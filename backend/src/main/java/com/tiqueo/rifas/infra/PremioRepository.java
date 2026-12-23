package com.tiqueo.rifas.infra;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.tiqueo.rifas.dominio.Premio;

public interface PremioRepository extends JpaRepository<Premio, Long> {

    List<Premio> findByRifaIdOrderByOrdenAsc(Long rifaId);

    @Query("select coalesce(max(p.orden), 0) from Premio p where p.rifaId = :rifaId")
    short ultimoOrden(Long rifaId);

    @Query("select count(p) from Premio p where p.rifaId = :rifaId and p.retiradoEn is null")
    long contarVigentes(Long rifaId);

    @Query("select p.id from Premio p where p.rifaId = :rifaId and p.retiradoEn is null order by p.orden")
    List<Long> idsVigentes(Long rifaId);

    @Query("select p.rifaId, count(p) from Premio p where p.rifaId in :rifas and p.retiradoEn is null group by p.rifaId")
    List<Object[]> contarVigentesPorRifa(Collection<Long> rifas);
}
