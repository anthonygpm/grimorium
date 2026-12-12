package io.github.anthonygpm.grimorium.usuario;

import java.util.List;

/**
 * Estilos de dado que cada pessoa pode escolher. O desenho fica no front; aqui só a lista.
 * O dado de pavor tem visual próprio e não é escolhível.
 */
public final class EstilosDeDado {

    public static final String PADRAO = "nanquim";

    public static final List<String> TODOS = List.of(
            PADRAO, "classico", "galaxia", "ornamentado-amarelo", "ornamentado-vermelho", "ornamentado-azul",
            "ornamentado-verde", "entalhe");

    private EstilosDeDado() {
    }
}
