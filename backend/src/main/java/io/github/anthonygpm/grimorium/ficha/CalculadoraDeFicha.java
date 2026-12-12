package io.github.anthonygpm.grimorium.ficha;

import java.util.Optional;
import java.util.UUID;

import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema;

/**
 * Calcula os valores de uma ficha. A trilha B depende só desta interface; a implementação
 * é {@link CalculadoraDeFichaPersistida} (ficha salva + sistema da mesa + motor de regras).
 */
public interface CalculadoraDeFicha {

    FichaCalculada calcular(UUID fichaId);

    /** Definição do sistema usado pela mesa (dado de pavor, críticos...). Vazio na calculadora de testes. */
    default Optional<DefinicaoSistema> definicaoDaMesa(UUID mesaId) {
        return Optional.empty();
    }
}
