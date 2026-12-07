package io.github.anthonygpm.grimorium.mesa;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ConviteRepository extends JpaRepository<Convite, UUID> {

    Optional<Convite> findByMesaIdAndRevogadoEmIsNull(UUID mesaId);

    @Query("SELECT c FROM Convite c JOIN FETCH c.mesa WHERE c.token = :token AND c.revogadoEm IS NULL")
    Optional<Convite> buscarAtivoPorToken(String token);
}
