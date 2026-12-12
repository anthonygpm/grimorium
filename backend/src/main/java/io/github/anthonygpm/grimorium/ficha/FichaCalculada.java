package io.github.anthonygpm.grimorium.ficha;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Valores de uma ficha depois de aplicadas todas as fórmulas do sistema
 * (modificadores, perícias, PV máximo etc.).
 *
 * <p>É o ponto de contato entre as trilhas: a trilha A (regras) produz,
 * a trilha B (rolagens, estado ao vivo) consome. As chaves de cada sistema
 * estão documentadas em {@code docs/chaves-dnd5e.md}.
 *
 * <p>Regras do contrato:
 * <ul>
 *   <li>Chaves em snake_case, sem acento (ex.: {@code atletismo}, {@code pv_max}).</li>
 *   <li>Todo valor é inteiro.</li>
 *   <li>{@link #valor(String)} com chave inexistente lança {@link ChaveDesconhecidaException},
 *       nunca devolve 0 silenciosamente.</li>
 *   <li>O objeto é imutável: representa a ficha no instante do cálculo.</li>
 * </ul>
 */
public interface FichaCalculada {

    UUID fichaId();

    /** Valor calculado da chave. */
    int valor(String chave);

    /** Indica se o sistema da ficha define essa chave. */
    boolean possui(String chave);

    /** Todos os valores calculados, sem ordem garantida. */
    Map<String, Integer> todos();

    /**
     * Expressão de dados pronta para rolar a chave, quando o sistema declara uma
     * {@code rolagem} para ela (ex.: {@code 1d8+1d6}). Vazio = rolagem padrão, 1d20 + valor.
     */
    default Optional<String> expressaoDeRolagem(String chave) {
        return Optional.empty();
    }

    /**
     * A rolagem da chave é um teste ({@code teste: true}): o dado de pavor rola junto, se a
     * ficha estiver com ele, e os críticos do sistema valem.
     */
    default boolean ehTeste(String chave) {
        return false;
    }
}
