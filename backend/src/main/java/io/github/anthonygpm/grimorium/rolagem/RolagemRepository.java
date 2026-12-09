package io.github.anthonygpm.grimorium.rolagem;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RolagemRepository extends JpaRepository<Rolagem, UUID> {

    List<Rolagem> findByMesaIdOrderByCriadoEmDesc(UUID mesaId, Pageable pageable);

    List<Rolagem> findByMesaIdAndSecretaFalseOrderByCriadoEmDesc(UUID mesaId, Pageable pageable);
}
