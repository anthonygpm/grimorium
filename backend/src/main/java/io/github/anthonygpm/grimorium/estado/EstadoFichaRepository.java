package io.github.anthonygpm.grimorium.estado;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EstadoFichaRepository extends JpaRepository<EstadoFicha, UUID> {

    List<EstadoFicha> findByMesaIdOrderByNomePersonagemAsc(UUID mesaId);

    Optional<EstadoFicha> findByFichaIdAndMesaId(UUID fichaId, UUID mesaId);
}
