package io.github.anthonygpm.grimorium.rolagem;

import java.util.UUID;

/** Evento interno disparado após remover uma rolagem do banco. */
public record RolagemRemovidaEvent(UUID mesaId, UUID autorId, boolean secreta, UUID rolagemId) {
}
