package io.github.anthonygpm.grimorium.ficha;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Campo;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Derivado;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.TipoCampo;
import io.github.anthonygpm.grimorium.sistema.LeitorDeDefinicao;
import io.github.anthonygpm.grimorium.sistema.LeitorDeDefinicaoTest;
import io.github.anthonygpm.grimorium.sistema.ValidadorDeSistema;
import tools.jackson.databind.json.JsonMapper;

class AvaliadorDeFichaTest {

    private final AvaliadorDeFicha avaliador = new AvaliadorDeFicha();
    private final UUID fichaId = UUID.randomUUID();

    private static final DefinicaoSistema EXEMPLO = new LeitorDeDefinicao(JsonMapper.builder().build(), new ValidadorDeSistema())
            .ler(LeitorDeDefinicaoTest.exemploMinimo());

    /** Sistema mínimo de um campo e um derivado, para testar regras de cálculo isoladas. */
    private static DefinicaoSistema comFormula(String formula) {
        return new DefinicaoSistema(1, "t", "Teste", "1.0.0", null, List.of(),
                List.of(new Campo("x", "X", TipoCampo.INTEIRO, 0, null, null, null)),
                List.of(new Derivado("r", "R", formula, null)), List.of());
    }

    private int calcular(String formula, int x) {
        return avaliador.avaliar(fichaId, comFormula(formula), Map.of("x", x)).valor("r");
    }

    @Test
    void guerreiroNivel5DoExemplo() {
        var ficha = avaliador.avaliar(fichaId, EXEMPLO, Map.of(
                "nivel", 5, "forca", 16, "constituicao", 15, "prof_atletismo", true, "pv_por_nivel", 8));

        assertThat(ficha.valor("mod_forca")).isEqualTo(3);
        assertThat(ficha.valor("bonus_proficiencia")).isEqualTo(3);
        assertThat(ficha.valor("atletismo")).isEqualTo(6);
        assertThat(ficha.valor("pv_max")).isEqualTo(50);              // 5 × (8 + 2)
        assertThat(ficha.valor("recurso_max_pv")).isEqualTo(50);
        assertThat(ficha.valor("recurso_max_dados_de_vida")).isEqualTo(5);
        assertThat(ficha.fichaId()).isEqualTo(fichaId);
    }

    @Test
    void camposAparecemNoResultadoEBooleanosViramUmOuZero() {
        var ficha = avaliador.avaliar(fichaId, EXEMPLO, Map.of("forca", 12, "prof_atletismo", true));

        assertThat(ficha.valor("forca")).isEqualTo(12);
        assertThat(ficha.valor("prof_atletismo")).isEqualTo(1);
    }

    @Test
    void camposAusentesUsamOPadrao() {
        var ficha = avaliador.avaliar(fichaId, EXEMPLO, Map.of());

        assertThat(ficha.valor("nivel")).isEqualTo(1);
        assertThat(ficha.valor("mod_forca")).isZero();
        assertThat(ficha.valor("atletismo")).isZero();                // sem proficiência
        assertThat(ficha.valor("pv_max")).isEqualTo(6);
    }

    @Test
    void semProficienciaOIfDevolveZero() {
        var ficha = avaliador.avaliar(fichaId, EXEMPLO, Map.of("forca", 16, "prof_atletismo", false));

        assertThat(ficha.valor("atletismo")).isEqualTo(3);
    }

    @Test
    void fracoesArredondamParaBaixoInclusiveNegativas() {
        assertThat(calcular("x / 2", 7)).isEqualTo(3);
        assertThat(calcular("x / 2", -1)).isEqualTo(-1);
        assertThat(calcular("floor((x - 10) / 2)", 9)).isEqualTo(-1);
        assertThat(calcular("ceiling(x / 2)", 7)).isEqualTo(4);
    }

    @Test
    void funcoesDisponiveis() {
        assertThat(calcular("max(1, x)", -5)).isEqualTo(1);
        assertThat(calcular("min(20, x)", 25)).isEqualTo(20);
        assertThat(calcular("abs(x)", -4)).isEqualTo(4);
        assertThat(calcular("IF(x >= 10, 1, 2)", 10)).isEqualTo(1);
    }

    @Test
    void comparacaoViraUmOuZero() {
        assertThat(calcular("x > 15", 16)).isEqualTo(1);
        assertThat(calcular("x > 15", 10)).isZero();
    }

    @Test
    void divisaoPorZeroViraErroComAChave() {
        assertThatThrownBy(() -> calcular("10 / x", 0))
                .isInstanceOf(ErroDeCalculoException.class)
                .hasMessageContaining("\"r\"");
    }

    @Test
    void valorBaseDoTipoErradoERecusado() {
        assertThatThrownBy(() -> avaliador.avaliar(fichaId, EXEMPLO, Map.of("forca", "dezesseis")))
                .isInstanceOf(ValorBaseInvalidoException.class)
                .hasMessageContaining("forca");
        assertThatThrownBy(() -> avaliador.avaliar(fichaId, EXEMPLO, Map.of("prof_atletismo", 1)))
                .isInstanceOf(ValorBaseInvalidoException.class);
    }

    @Test
    void valorForaDoLimiteNaoBloqueiaOCalculo() {
        // Decisão do escopo: o site avisa (#13), não bloqueia.
        var ficha = avaliador.avaliar(fichaId, EXEMPLO, Map.of("forca", 40));

        assertThat(ficha.valor("mod_forca")).isEqualTo(15);
    }

    @Test
    void rolagemDeclaradaSaiComOsValoresDaFicha() {
        var leitor = new LeitorDeDefinicao(JsonMapper.builder().build(), new ValidadorDeSistema());
        String json = io.github.anthonygpm.grimorium.sistema.LeitorDeDefinicaoTest.exemploMinimo()
                .replace("\"chave\": \"forca\",", "\"rolagem\": \"1d{forca} + 1d{constituicao}\", \"chave\": \"forca\",")
                .replace("\"chave\": \"atletismo\",", "\"rolagem\": \"1d20+{atletismo}\", \"chave\": \"atletismo\",");
        var sistema = leitor.ler(json);

        var calculada = avaliador.avaliar(fichaId, sistema, Map.of("forca", 8, "constituicao", 6, "nivel", 1));

        assertThat(calculada.expressaoDeRolagem("forca")).contains("1d8+1d6");
        // Força 8 dá modificador -1: o sinal se ajusta ("+-1" vira "-1").
        assertThat(calculada.expressaoDeRolagem("atletismo")).contains("1d20-1");
        assertThat(calculada.expressaoDeRolagem("constituicao")).isEmpty();
    }
}
