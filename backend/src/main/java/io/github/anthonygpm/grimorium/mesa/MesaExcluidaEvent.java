package io.github.anthonygpm.grimorium.mesa;

import java.util.List;
import java.util.UUID;

/**
 * Evento interno emitido quando o mestre exclui uma mesa. Leva quem ainda estava nela
 * (menos o mestre) para avisar e fechar as assinaturas em tempo real depois do commit.
 */
public record MesaExcluidaEvent(UUID mesaId, String nome, List<UUID> participantes) {
}
