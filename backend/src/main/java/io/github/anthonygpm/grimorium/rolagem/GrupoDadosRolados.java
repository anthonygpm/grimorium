package io.github.anthonygpm.grimorium.rolagem;

import java.util.List;

/**
 * Resultado de um termo de dados dentro de uma rolagem (ex.: {@code 2d6} ou {@code 1d20} com vantagem).
 *
 * @param lados quantidade de faces do dado (ex.: 20)
 * @param sinal +1 para soma ou -1 para subtração
 * @param valores todos os valores rolados (2 valores em vantagem/desvantagem)
 * @param escolhidos valores efetivamente somados no total
 */
public record GrupoDadosRolados(int lados, int sinal, List<Integer> valores, List<Integer> escolhidos) {
}
