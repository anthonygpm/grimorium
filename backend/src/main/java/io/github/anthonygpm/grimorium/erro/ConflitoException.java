package io.github.anthonygpm.grimorium.erro;

/** Pedido válido, mas que conflita com o estado atual (ex.: e-mail já cadastrado). */
public class ConflitoException extends RuntimeException {

    public ConflitoException(String mensagem) {
        super(mensagem);
    }
}
