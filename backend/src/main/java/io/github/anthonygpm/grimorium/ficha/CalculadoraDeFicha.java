package io.github.anthonygpm.grimorium.ficha;

import java.util.UUID;

/**
 * Calcula os valores de uma ficha. A trilha B depende só desta interface:
 * quando o motor real (#6) ficar pronto, ele substitui a implementação falsa
 * sem nenhuma mudança em quem consome.
 */
public interface CalculadoraDeFicha {

    FichaCalculada calcular(UUID fichaId);
}
