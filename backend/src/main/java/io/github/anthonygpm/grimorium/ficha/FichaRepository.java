package io.github.anthonygpm.grimorium.ficha;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FichaRepository extends JpaRepository<Ficha, UUID> {

    List<Ficha> findByMesaIdOrderByNomeAsc(UUID mesaId);

    Optional<Ficha> findByIdAndMesaId(UUID id, UUID mesaId);

    List<Ficha> findByMesaIdIn(Collection<UUID> mesaIds);
}
