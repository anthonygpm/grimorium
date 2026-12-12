package io.github.anthonygpm.grimorium.ficha;

import java.util.UUID;

/**
 * Uma ficha foi excluída. Publicado dentro da transação da exclusão: o encontro tira o
 * combatente da ficha e, depois do commit, a mesa ao vivo some com o card.
 */
public record FichaExcluidaEvent(UUID mesaId, UUID fichaId, String nome) {
}
