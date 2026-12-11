package io.github.anthonygpm.grimorium.encontro;

import java.util.UUID;

import io.github.anthonygpm.grimorium.encontro.EncontroDtos.EncontroEstadoResponse;

/**
 * Evento interno publicado quando o encontro ativo da mesa muda e deve ser enviado em tempo real.
 */
public record EncontroAtualizadoEvent(UUID mesaId, EncontroEstadoResponse estado) {
}
