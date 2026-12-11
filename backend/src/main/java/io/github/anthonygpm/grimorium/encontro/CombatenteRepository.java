package io.github.anthonygpm.grimorium.encontro;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CombatenteRepository extends JpaRepository<Combatente, UUID> {

    List<Combatente> findByEncontroIdOrderByOrdemAsc(UUID encontroId);

    Optional<Combatente> findByIdAndEncontroId(UUID id, UUID encontroId);
}
