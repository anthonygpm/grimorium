package io.github.anthonygpm.grimorium.sistema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Derivado;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Extração de variáveis, sintaxe pelo EvalEx e ordem de cálculo com detecção de ciclos. */
class FormulasEOrdemTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private final LeitorDeDefinicao leitor = new LeitorDeDefinicao(json, new ValidadorDeSistema());

    private static Derivado derivado(String chave, String formula) {
        return new Derivado(chave, chave, formula, null);
    }

    @Test
    void variaveisIgnoramFuncoesELiterais() {
        assertThat(Formulas.variaveis("mod_forca + IF(prof_atletismo && true, bonus, 0) + floor(nivel / 2)"))
                .containsExactly("mod_forca", "prof_atletismo", "bonus", "nivel");
    }

    @Test
    void funcoesSaoAceitasEmQualquerCaixa() {
        assertThat(Formulas.funcoesDesconhecidas("FLOOR(a) + Ceiling(b) + if(c, 1, 0) + piso(d)"))
                .containsExactly("piso");
    }

    @Test
    void sintaxeInvalidaEDetectada() {
        assertThat(Formulas.erroDeSintaxe("floor((forca - 10) / 2")).isNotNull();
        assertThat(Formulas.erroDeSintaxe("forca + * 2")).isNotNull();
        assertThat(Formulas.erroDeSintaxe("floor((forca - 10) / 2)")).isNull();
    }

    @Test
    void ordemColocaDependenciasPrimeiro() {
        var resultado = OrdemDeCalculo.calcular(List.of(
                derivado("atletismo", "mod_forca + bonus"),
                derivado("mod_forca", "floor((forca - 10) / 2)"),
                derivado("bonus", "2 + floor((nivel - 1) / 4)")));

        var ordem = resultado.ordem().stream().map(Derivado::chave).toList();
        assertThat(resultado.ciclo()).isEmpty();
        assertThat(ordem.indexOf("mod_forca")).isLessThan(ordem.indexOf("atletismo"));
        assertThat(ordem.indexOf("bonus")).isLessThan(ordem.indexOf("atletismo"));
    }

    @Test
    void cicloEDetectadoComOCaminho() {
        var resultado = OrdemDeCalculo.calcular(List.of(
                derivado("a", "b + 1"),
                derivado("b", "c + 1"),
                derivado("c", "a + 1")));

        assertThat(resultado.ciclo()).get().satisfies(ciclo -> {
            assertThat(ciclo.caminho()).containsExactly("a", "b", "c", "a");
            assertThat(ciclo.descricao()).isEqualTo("a → b → c → a");
        });
    }

    @Test
    void derivadoQueDependeDeSiMesmoEUmCiclo() {
        assertThat(OrdemDeCalculo.calcular(List.of(derivado("a", "a + 1"))).ciclo()).isPresent();
    }

    @Test
    void validadorRecusaCicloComCaminhoNoJson() {
        var definicao = (ObjectNode) json.readTree(LeitorDeDefinicaoTest.exemploMinimo());
        // mod_forca passa a depender de atletismo, que já depende de mod_forca.
        ((ObjectNode) ((ArrayNode) definicao.get("derivados")).get(1)).put("formula", "atletismo + 1");

        var erros = catchThrowableOfType(DefinicaoInvalidaException.class,
                () -> leitor.ler(json.writeValueAsString(definicao))).erros();

        assertThat(erros).singleElement().satisfies(erro -> {
            assertThat(erro.caminho()).startsWith("derivados[");
            assertThat(erro.mensagem()).contains("Dependência circular", "atletismo", "mod_forca");
        });
    }

    @Test
    void validadorRecusaErroDeSintaxe() {
        var definicao = (ObjectNode) json.readTree(LeitorDeDefinicaoTest.exemploMinimo());
        ((ObjectNode) ((ArrayNode) definicao.get("derivados")).get(1)).put("formula", "floor((forca - 10) / 2");

        var erros = catchThrowableOfType(DefinicaoInvalidaException.class,
                () -> leitor.ler(json.writeValueAsString(definicao))).erros();

        assertThat(erros).singleElement().satisfies(erro -> {
            assertThat(erro.caminho()).isEqualTo("derivados[1].formula");
            assertThat(erro.mensagem()).startsWith("Erro de sintaxe");
        });
    }
}
