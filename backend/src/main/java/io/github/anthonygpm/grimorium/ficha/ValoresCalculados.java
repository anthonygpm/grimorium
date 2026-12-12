package io.github.anthonygpm.grimorium.ficha;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * Implementação padrão e imutável de {@link FichaCalculada} sobre um mapa de valores.
 * Usada tanto pela calculadora falsa quanto, depois, pelo motor real.
 */
public record ValoresCalculados(UUID fichaId, Map<String, Integer> valores, Map<String, String> rolagens,
                                Map<String, Integer> pavorPorTeste)
        implements FichaCalculada {

    public ValoresCalculados {
        Objects.requireNonNull(fichaId, "fichaId");
        valores = Map.copyOf(valores);
        rolagens = Map.copyOf(rolagens);
        pavorPorTeste = Map.copyOf(pavorPorTeste);
    }

    /** Sem rolagens declaradas: todas as chaves rolam 1d20 + valor. */
    public ValoresCalculados(UUID fichaId, Map<String, Integer> valores) {
        this(fichaId, valores, Map.of(), Map.of());
    }

    @Override
    public OptionalInt dadoDePavor(String chave) {
        Integer faces = pavorPorTeste.get(chave);
        return faces == null ? OptionalInt.empty() : OptionalInt.of(faces);
    }

    @Override
    public Optional<String> expressaoDeRolagem(String chave) {
        return Optional.ofNullable(rolagens.get(chave));
    }

    @Override
    public int valor(String chave) {
        Integer valor = valores.get(chave);
        if (valor == null) {
            throw new ChaveDesconhecidaException(fichaId, chave);
        }
        return valor;
    }

    @Override
    public boolean possui(String chave) {
        return valores.containsKey(chave);
    }

    @Override
    public Map<String, Integer> todos() {
        return valores;
    }
}
