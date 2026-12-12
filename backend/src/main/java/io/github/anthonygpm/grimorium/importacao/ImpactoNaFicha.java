package io.github.anthonygpm.grimorium.importacao;

import java.util.List;
import java.util.UUID;

/**
 * Uma ficha que perde valores com a atualização do sistema.
 *
 * @param campos os valores que voltam ao padrão do campo (ou somem, se o campo foi removido)
 */
public record ImpactoNaFicha(UUID fichaId, String fichaNome, UUID mesaId, String mesaNome, List<CampoAfetado> campos) {

    /**
     * @param chave o campo, como está na ficha
     * @param valorAtual o valor que a ficha tem hoje, como texto
     * @param motivo por que o valor não serve mais, pronto para mostrar na tela
     */
    public record CampoAfetado(String chave, String valorAtual, String motivo) {
    }
}
