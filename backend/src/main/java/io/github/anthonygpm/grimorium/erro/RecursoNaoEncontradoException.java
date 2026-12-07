package io.github.anthonygpm.grimorium.erro;

/** Recurso inexistente ou inacessível para o usuário atual (HTTP 404). */
public class RecursoNaoEncontradoException extends RuntimeException {

    public RecursoNaoEncontradoException(String mensagem) {
        super(mensagem);
    }
}
