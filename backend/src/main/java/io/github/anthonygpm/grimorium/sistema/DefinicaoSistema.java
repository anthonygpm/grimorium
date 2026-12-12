package io.github.anthonygpm.grimorium.sistema;

import java.util.List;
import java.util.Map;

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
        List<Recurso> recursos,
        DadoDePavor dadoDePavor,
        List<Personagem> personagens,
        Critico critico) {

    public static final int FORMATO_ATUAL = 1;

    public DefinicaoSistema(Integer formato, String id, String nome, String versao, String descricao,
                            List<Grupo> grupos, List<Campo> campos, List<Derivado> derivados, List<Recurso> recursos) {
        this(formato, id, nome, versao, descricao, grupos, campos, derivados, recursos, null, null, null);
    }

    public List<Personagem> personagens() {
        return personagens == null ? List.of() : personagens;
    }

    /** O personagem pronto com esta chave, se houver. */
    public java.util.Optional<Personagem> personagem(String chave) {
        return personagens().stream().filter(p -> p != null && chave.equals(p.chave())).findFirst();
    }

    /**
     * Personagem pronto (ex.: as fichas prontas de uma aventura): ao criar uma ficha, dá para
     * partir dele, com os valores preenchidos e a foto.
     *
     * @param valoresBase valores dos campos do sistema (os ausentes ficam no padrão)
     * @param foto        data URL de uma imagem PNG, JPEG ou WebP (opcional)
     */
    public record Personagem(String chave, String nome, String descricao, Map<String, Object> valoresBase,
                             String foto) {

        public Map<String, Object> valoresBase() {
            return valoresBase == null ? Map.of() : valoresBase;
        }
    }

    /**
     * Dado que rola junto nos testes de quem está com ele, não soma e anula os dados do teste
     * menores que ele (ex.: dado de pavor do Ordem Paranormal 2). Opcional. Quem tem o dado fica
     * no estado ao vivo da ficha: aplicar dá o dado inicial, aplicar de novo sobe um passo, e
     * sair 1 no dado encerra o efeito.
     *
     * @param campo          obsoleto (o dado ficava num campo da ficha); aceito e ignorado
     * @param inicial        faces do dado ao receber o efeito: 4, 6, 8, 10 ou 12 (padrão 6)
     * @param recurso        recurso gasto para controlar ou abraçar o pavor (ex.: "pd"); sem ele, nada disso
     * @param custoControlar quanto do recurso reduz o dado em um passo, só naquele teste (padrão 1)
     * @param custoAbracar   quanto do recurso converte o dado em dado bônus, só naquele teste (padrão 5)
     */
    public record DadoDePavor(String campo, Integer inicial, String recurso, Integer custoControlar,
                              Integer custoAbracar) {

        public int facesIniciais() {
            return inicial == null ? 6 : inicial;
        }

        public int custoDeControlar() {
            return custoControlar == null ? 1 : custoControlar;
        }

        public int custoDeAbracar() {
            return custoAbracar == null ? 5 : custoAbracar;
        }
    }

    /**
     * Críticos dos testes (rolagens com {@code teste: true}), contando todos os dados rolados,
     * inclusive os anulados pelo dado de pavor (ex.: Ordem Paranormal 2). Opcional.
     *
     * @param iguaisMinimo      dois ou mais dados iguais com este valor ou mais: sucesso crítico
     * @param falhaTodosUm      todos os dados em 1: falha crítica
     * @param descartarMenorCom com esta quantidade de dados ou mais, o menor fica de fora da conta
     */
    public record Critico(Integer iguaisMinimo, Boolean falhaTodosUm, Integer descartarMenorCom) {
    }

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

    /**
     * Valor base que o jogador preenche.
     *
     * @param rolagem como a aba "Da ficha" rola este campo (ex.: {@code 1d{fisico}+1d{luta}});
     *                nulo = 1d20 + valor. Ver {@link ExpressaoDeRolagem}.
     * @param teste   a rolagem é um teste, e o {@link DadoDePavor} rola junto
     */
    public record Campo(String chave, String rotulo, TipoCampo tipo, Object padrao,
                        Integer min, Integer max, String grupo, String rolagem, Boolean teste) {

        public Campo(String chave, String rotulo, TipoCampo tipo, Object padrao, Integer min, Integer max, String grupo) {
            this(chave, rotulo, tipo, padrao, min, max, grupo, null, null);
        }

        /** A rolagem é um teste: o {@link DadoDePavor}, se houver, rola junto. */
        public boolean ehTeste() {
            return Boolean.TRUE.equals(teste);
        }
    }

    /**
     * Valor calculado por fórmula a partir de campos e de outros derivados.
     *
     * @param rolagem como a aba "Da ficha" rola este valor; nulo = 1d20 + valor
     */
    public record Derivado(String chave, String rotulo, String formula, String grupo, String rolagem, Boolean teste) {

        public Derivado(String chave, String rotulo, String formula, String grupo) {
            this(chave, rotulo, formula, grupo, null, null);
        }

        /** A rolagem é um teste: o {@link DadoDePavor}, se houver, rola junto. */
        public boolean ehTeste() {
            return Boolean.TRUE.equals(teste);
        }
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
