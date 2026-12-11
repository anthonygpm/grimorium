package io.github.anthonygpm.grimorium.rolagem;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

/** Fonte de aleatoriedade no servidor para geração de dados. */
public interface GeradorDeDados {

    /** Retorna um valor inteiro aleatório entre 1 e {@code lados} (inclusive). */
    int rolarDado(int lados);

    @Component
    final class GeradorSeguroDeDados implements GeradorDeDados {

        private final SecureRandom random = new SecureRandom();

        @Override
        public int rolarDado(int lados) {
            return 1 + random.nextInt(lados);
        }
    }
}
