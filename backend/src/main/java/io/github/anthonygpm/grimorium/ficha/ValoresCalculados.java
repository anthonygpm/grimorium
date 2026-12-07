package io.github.anthonygpm.grimorium.ficha;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Implementação padrão e imutável de {@link FichaCalculada} sobre um mapa de valores.
 * Usada tanto pela calculadora falsa quanto, depois, pelo motor real.
 */
public record ValoresCalculados(UUID fichaId, Map<String, Integer> valores) implements FichaCalculada {

    public ValoresCalculados {
        Objects.requireNonNull(fichaId, "fichaId");
        valores = Map.copyOf(valores);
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
