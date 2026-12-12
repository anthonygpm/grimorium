package io.github.anthonygpm.grimorium.rolagem;

import java.util.List;

/**
 * Resultado de um termo de dados dentro de uma rolagem (ex.: {@code 2d6} ou {@code 1d20} com vantagem).
 *
 * @param lados quantidade de faces do dado (ex.: 20)
 * @param sinal +1 para soma ou -1 para subtração
 * @param valores todos os valores rolados (2 valores em vantagem/desvantagem)
 * @param escolhidos valores efetivamente somados no total (sem os descartados pela vantagem
 *                   ou anulados pelo dado de pavor)
 * @param pavor o grupo é o dado de pavor: não soma, só anula os dados menores que ele
 */
public record GrupoDadosRolados(int lados, int sinal, List<Integer> valores, List<Integer> escolhidos, boolean pavor) {

    public GrupoDadosRolados(int lados, int sinal, List<Integer> valores, List<Integer> escolhidos) {
        this(lados, sinal, valores, escolhidos, false);
    }
}
