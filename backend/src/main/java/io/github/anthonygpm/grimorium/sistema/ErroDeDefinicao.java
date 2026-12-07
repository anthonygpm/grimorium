package io.github.anthonygpm.grimorium.sistema;

/**
 * Um problema numa definição de sistema.
 *
 * @param caminho onde está o problema, no formato do JSON (ex.: {@code derivados[3].formula})
 * @param mensagem o que está errado, em português, pronto para mostrar ao mestre
 */
public record ErroDeDefinicao(String caminho, String mensagem) {
}
