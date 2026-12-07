package io.github.anthonygpm.grimorium.erro;

/** Ação proibida para o papel do usuário autenticado (HTTP 403). */
public class AcessoNegadoException extends RuntimeException {

    public AcessoNegadoException(String mensagem) {
        super(mensagem);
    }
}
