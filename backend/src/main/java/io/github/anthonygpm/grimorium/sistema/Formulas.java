package io.github.anthonygpm.grimorium.sistema;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.ezylang.evalex.Expression;
import com.ezylang.evalex.parser.ParseException;

/**
 * Utilidades sobre o texto das fórmulas: quais variáveis e funções elas citam
 * e se a sintaxe é válida. As fórmulas são avaliadas pelo EvalEx, que só faz
 * contas e lógica: não há como uma fórmula executar código no servidor.
 */
public final class Formulas {

    /** Funções aceitas (nomes do EvalEx, sem diferença entre maiúsculas e minúsculas). */
    public static final Set<String> FUNCOES = Set.of("floor", "ceiling", "min", "max", "abs", "if");

    /** Literais e constantes do EvalEx: não podem ser usados como chave. */
    static final Set<String> LITERAIS = Set.of("true", "false", "null", "pi", "e");

    private static final Pattern IDENTIFICADOR = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private Formulas() {
    }

    /** Variáveis citadas (tudo que não é função nem literal), na ordem em que aparecem. */
    public static Set<String> variaveis(String formula) {
        Set<String> variaveis = new LinkedHashSet<>();
        Matcher matcher = IDENTIFICADOR.matcher(formula);
        while (matcher.find()) {
            String nome = matcher.group();
            if (!ehChamadaDeFuncao(formula, matcher.end()) && !LITERAIS.contains(nome)) {
                variaveis.add(nome);
            }
        }
        return variaveis;
    }

    /** Funções citadas que não estão em {@link #FUNCOES}. */
    public static Set<String> funcoesDesconhecidas(String formula) {
        Set<String> desconhecidas = new LinkedHashSet<>();
        Matcher matcher = IDENTIFICADOR.matcher(formula);
        while (matcher.find()) {
            String nome = matcher.group();
            if (ehChamadaDeFuncao(formula, matcher.end()) && !FUNCOES.contains(nome.toLowerCase(Locale.ROOT))) {
                desconhecidas.add(nome);
            }
        }
        return desconhecidas;
    }

    /** Mensagem do erro de sintaxe, ou {@code null} se a fórmula for válida. */
    public static String erroDeSintaxe(String formula) {
        try {
            new Expression(formula).validate();
            return null;
        } catch (ParseException e) {
            return e.getMessage();
        }
    }

    private static boolean ehChamadaDeFuncao(String formula, int fimDoNome) {
        int i = fimDoNome;
        while (i < formula.length() && Character.isWhitespace(formula.charAt(i))) {
            i++;
        }
        return i < formula.length() && formula.charAt(i) == '(';
    }
}
