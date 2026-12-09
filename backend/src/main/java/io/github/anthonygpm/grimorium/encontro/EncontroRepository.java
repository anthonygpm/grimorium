package io.github.anthonygpm.grimorium.encontro;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface EncontroRepository extends JpaRepository<Encontro, UUID> {

    Optional<Encontro> findByMesaIdAndAtivoTrue(UUID mesaId);

    boolean existsByMesaIdAndAtivoTrue(UUID mesaId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Encontro e WHERE e.mesaId = :mesaId AND e.ativo = true")
    Optional<Encontro> buscarAtivoParaEdicao(@Param("mesaId") UUID mesaId);
}
