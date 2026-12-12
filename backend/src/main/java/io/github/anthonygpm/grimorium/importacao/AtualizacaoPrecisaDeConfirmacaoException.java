package io.github.anthonygpm.grimorium.importacao;

import java.util.List;

/**
 * A atualização muda campos que fichas já usam. Nada foi salvo: o front mostra as fichas
 * afetadas e repete o pedido com {@code confirmar=true}. Vira 409.
 */
public class AtualizacaoPrecisaDeConfirmacaoException extends RuntimeException {

    private final List<ImpactoNaFicha> impactos;

    public AtualizacaoPrecisaDeConfirmacaoException(List<ImpactoNaFicha> impactos) {
        super(impactos.size() == 1
                ? "A atualização muda campos usados por 1 ficha. Confirme para continuar."
                : "A atualização muda campos usados por " + impactos.size() + " fichas. Confirme para continuar.");
        this.impactos = List.copyOf(impactos);
    }

    public List<ImpactoNaFicha> impactos() {
        return impactos;
    }
}
