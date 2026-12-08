package io.github.anthonygpm.grimorium.mesa;

import java.util.UUID;

/** Evento interno emitido quando um jogador é removido de uma mesa pelo mestre. */
public record ParticipanteRemovidoEvent(UUID mesaId, UUID usuarioId) {
}
