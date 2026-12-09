package io.github.anthonygpm.grimorium.ficha;

import java.util.UUID;

/**
 * Calcula os valores de uma ficha. A trilha B depende só desta interface; a implementação
 * é {@link CalculadoraDeFichaPersistida} (ficha salva + sistema da mesa + motor de regras).
 */
public interface CalculadoraDeFicha {

    FichaCalculada calcular(UUID fichaId);
}
