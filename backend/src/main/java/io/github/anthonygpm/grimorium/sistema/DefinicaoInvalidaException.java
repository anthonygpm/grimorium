package io.github.anthonygpm.grimorium.sistema;

import java.util.List;

/** A definição tem um ou mais problemas; todos vêm juntos, para o mestre corrigir de uma vez. */
public class DefinicaoInvalidaException extends RuntimeException {

    private final List<ErroDeDefinicao> erros;

    public DefinicaoInvalidaException(List<ErroDeDefinicao> erros) {
        super("Definição de sistema inválida: " + erros.size() + " problema(s).");
        this.erros = List.copyOf(erros);
    }

    public List<ErroDeDefinicao> erros() {
        return erros;
    }
}
