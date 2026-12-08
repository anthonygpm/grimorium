package io.github.anthonygpm.grimorium.estado;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

public interface EstadoFichaRepository extends JpaRepository<EstadoFicha, UUID> {

    List<EstadoFicha> findByMesaIdOrderByNomePersonagemAsc(UUID mesaId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EstadoFicha> findByFichaIdAndMesaId(UUID fichaId, UUID mesaId);
}
