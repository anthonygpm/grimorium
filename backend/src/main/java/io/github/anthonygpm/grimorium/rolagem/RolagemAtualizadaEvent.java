package io.github.anthonygpm.grimorium.rolagem;

import java.util.UUID;

import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.RolagemResponse;

/** Evento interno disparado após atualizar uma rolagem no banco. */
public record RolagemAtualizadaEvent(UUID mesaId, UUID autorId, boolean secreta, RolagemResponse resposta) {
}
