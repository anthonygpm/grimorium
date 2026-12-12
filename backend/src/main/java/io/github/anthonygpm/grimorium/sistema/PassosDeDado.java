package io.github.anthonygpm.grimorium.sistema;

import java.util.List;

/**
 * Dados em passos (d4 &lt; d6 &lt; d8 &lt; d10 &lt; d12), como no Ordem Paranormal 2: aumentar ou
 * reduzir um passo troca o dado pelo vizinho, sem passar de d12 nem de d4.
 */
public final class PassosDeDado {

    public static final List<Integer> FACES = List.of(4, 6, 8, 10, 12);

    private PassosDeDado() {
    }

    public static boolean valido(int faces) {
        return FACES.contains(faces);
    }

    /** Um passo acima, parando em d12. */
    public static int aumentar(int faces) {
        int i = FACES.indexOf(faces);
        return i < 0 || i == FACES.size() - 1 ? faces : FACES.get(i + 1);
    }

    /** {@code passos} passos abaixo, parando em d4. */
    public static int reduzir(int faces, int passos) {
        int i = FACES.indexOf(faces);
        return i < 0 ? faces : FACES.get(Math.max(0, i - passos));
    }

    /** Quantos passos dá para reduzir até chegar em d4. */
    public static int passosAteOMinimo(int faces) {
        return Math.max(0, FACES.indexOf(faces));
    }
}
