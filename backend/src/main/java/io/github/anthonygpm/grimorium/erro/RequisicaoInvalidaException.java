package io.github.anthonygpm.grimorium.erro;

import java.util.Map;

/** Pedido com um valor que não passa numa regra de negócio (ex.: sistema inexistente). Vira 400. */
public class RequisicaoInvalidaException extends RuntimeException {

    private final Map<String, String> campos;

    public RequisicaoInvalidaException(String campo, String mensagem) {
        super(mensagem);
        this.campos = Map.of(campo, mensagem);
    }

    public Map<String, String> campos() {
        return campos;
    }
}
