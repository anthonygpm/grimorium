package io.github.anthonygpm.grimorium.ficha;

/** Uma fórmula não pôde ser calculada para esta ficha (ex.: divisão por zero). */
public class ErroDeCalculoException extends RuntimeException {

    private final String chave;

    public ErroDeCalculoException(String chave, String motivo) {
        super("Não foi possível calcular \"" + chave + "\": " + motivo + ".");
        this.chave = chave;
    }

    public String chave() {
        return chave;
    }
}
