package io.github.anthonygpm.grimorium.sistema;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Definição de um sistema de RPG como dado. Formato documentado em docs/formato-sistema.md.
 *
 * <p>Os campos são todos anuláveis de propósito: a validação ({@link ValidadorDeSistema})
 * aponta exatamente o que falta, em vez de o JSON ser recusado com um erro genérico.
 */
public record DefinicaoSistema(
        Integer formato,
        String id,
        String nome,
        String versao,
        String descricao,
        List<Grupo> grupos,
        List<Campo> campos,
        List<Derivado> derivados,
        List<Recurso> recursos) {

    public static final int FORMATO_ATUAL = 1;

    public List<Grupo> grupos() {
        return grupos == null ? List.of() : grupos;
    }

    public List<Campo> campos() {
        return campos == null ? List.of() : campos;
    }

    public List<Derivado> derivados() {
        return derivados == null ? List.of() : derivados;
    }

    public List<Recurso> recursos() {
        return recursos == null ? List.of() : recursos;
    }

    /** Seção da ficha usada para organizar a tela (ex.: "Atributos", "Perícias"). */
    public record Grupo(String chave, String rotulo) {
    }

    /** Valor base que o jogador preenche. */
    public record Campo(String chave, String rotulo, TipoCampo tipo, Object padrao,
                        Integer min, Integer max, String grupo) {
    }

    /** Valor calculado por fórmula a partir de campos e de outros derivados. */
    public record Derivado(String chave, String rotulo, String formula, String grupo) {
    }

    /** Recurso que se gasta e recupera durante a sessão (PV, espaços de magia, sanidade...). */
    public record Recurso(String chave, String rotulo, String maximo) {

        /** Chave em que o máximo calculado aparece na FichaCalculada. */
        public String chaveDoMaximo() {
            return PREFIXO_MAXIMO + chave;
        }
    }

    public static final String PREFIXO_MAXIMO = "recurso_max_";

    public enum TipoCampo {
        @JsonProperty("inteiro")
        INTEIRO,
        @JsonProperty("booleano")
        BOOLEANO
    }
}
