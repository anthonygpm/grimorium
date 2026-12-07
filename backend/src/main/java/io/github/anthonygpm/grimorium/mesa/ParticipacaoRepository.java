package io.github.anthonygpm.grimorium.mesa;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ParticipacaoRepository extends JpaRepository<Participacao, UUID> {

    @Query("SELECT p FROM Participacao p JOIN FETCH p.mesa WHERE p.usuario.id = :usuarioId ORDER BY p.mesa.criadoEm DESC")
    List<Participacao> listarDoUsuario(UUID usuarioId);

    @Query("SELECT p FROM Participacao p JOIN FETCH p.mesa WHERE p.mesa.id = :mesaId AND p.usuario.id = :usuarioId")
    Optional<Participacao> buscarNaMesa(UUID mesaId, UUID usuarioId);

    @Query("SELECT p FROM Participacao p JOIN FETCH p.usuario WHERE p.mesa.id = :mesaId ORDER BY p.entrouEm ASC")
    List<Participacao> listarParticipantesDaMesa(UUID mesaId);
}
