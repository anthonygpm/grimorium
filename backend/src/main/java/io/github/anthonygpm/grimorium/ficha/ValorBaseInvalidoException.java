package io.github.anthonygpm.grimorium.ficha;

/** Um valor base da ficha tem o tipo errado para o campo (ex.: texto num campo inteiro). */
public class ValorBaseInvalidoException extends RuntimeException {

    private final String chave;

    public ValorBaseInvalidoException(String chave, String motivo) {
        super("O campo \"" + chave + "\" " + motivo + ".");
        this.chave = chave;
    }

    public String chave() {
        return chave;
    }
}
