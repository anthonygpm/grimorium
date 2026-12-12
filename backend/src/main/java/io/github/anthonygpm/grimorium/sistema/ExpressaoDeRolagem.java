package io.github.anthonygpm.grimorium.sistema;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Modelo de rolagem de um campo ou derivado: uma expressão de dados em que {@code {chave}}
 * vira o valor calculado da ficha. Em sistemas de "dado do atributo + dado da perícia"
 * (ex.: Ordem Paranormal 2), {@code 1d{fisico}+1d{luta}} com Físico 8 e Luta 6 vira {@code 1d8+1d6}.
 * Também serve para modificadores: {@code 1d20+{atletismo}}.
 */
public final class ExpressaoDeRolagem {

    static final int TAMANHO_MAXIMO = 100;

    private static final Pattern MARCADOR = Pattern.compile("\\{([a-z][a-z0-9_]*)}");
    /** Mesma gramática do motor de rolagem: termos {@code NdM} ou números, ligados por + e -. */
    private static final Pattern EXPRESSAO = Pattern.compile(
            "[+-]?(\\d*d\\d+|\\d+)([+-](\\d*d\\d+|\\d+))*");

    private ExpressaoDeRolagem() {
    }

    /** As chaves citadas no modelo, na ordem em que aparecem. */
    public static Set<String> chavesCitadas(String modelo) {
        Set<String> chaves = new LinkedHashSet<>();
        Matcher matcher = MARCADOR.matcher(modelo);
        while (matcher.find()) {
            chaves.add(matcher.group(1));
        }
        return chaves;
    }

    /** Troca cada {@code {chave}} pelo valor; valores negativos depois de + ou - viram a operação certa. */
    public static String resolver(String modelo, Map<String, Integer> valores) {
        Matcher matcher = MARCADOR.matcher(modelo);
        StringBuilder resultado = new StringBuilder();
        while (matcher.find()) {
            Integer valor = valores.get(matcher.group(1));
            matcher.appendReplacement(resultado, String.valueOf(valor == null ? 0 : valor));
        }
        matcher.appendTail(resultado);
        return resultado.toString().replaceAll("\\s+", "").replace("+-", "-").replace("--", "+");
    }

    /** Erro de formato do modelo, ou nulo se ele é válido (as chaves são checadas à parte). */
    static String problemaDeFormato(String modelo) {
        if (modelo.isBlank()) {
            return "Informe a expressão de rolagem ou remova a propriedade.";
        }
        if (modelo.length() > TAMANHO_MAXIMO) {
            return "Use no máximo " + TAMANHO_MAXIMO + " caracteres.";
        }
        // Cada marcador vira 6 só para conferir a gramática.
        String exemplo = MARCADOR.matcher(modelo.replaceAll("\\s+", "")).replaceAll("6");
        if (!EXPRESSAO.matcher(exemplo).matches()) {
            return "Expressão inválida: use dados e números ligados por + ou -, com {chave} para valores da ficha "
                    + "(ex.: 1d{fisico}+1d{luta} ou 1d20+{atletismo}).";
        }
        if (!exemplo.contains("d")) {
            return "A expressão precisa ter pelo menos um dado (ex.: 1d{fisico}).";
        }
        return null;
    }
}
