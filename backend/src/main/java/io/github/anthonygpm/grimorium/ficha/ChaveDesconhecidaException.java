package io.github.anthonygpm.grimorium.ficha;

import java.util.UUID;

/** Pedido de um valor que o sistema da ficha não define. */
public class ChaveDesconhecidaException extends RuntimeException {

    public ChaveDesconhecidaException(UUID fichaId, String chave) {
        super("A ficha " + fichaId + " não tem o valor \"" + chave + "\".");
    }
}
