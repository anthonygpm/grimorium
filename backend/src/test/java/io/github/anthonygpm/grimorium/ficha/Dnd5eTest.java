package io.github.anthonygpm.grimorium.ficha;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema;
import io.github.anthonygpm.grimorium.sistema.LeitorDeDefinicao;
import io.github.anthonygpm.grimorium.sistema.ValidadorDeSistema;
import tools.jackson.databind.json.JsonMapper;

/**
 * A definição real do D&D 5e ({@code sistemas/dnd5e.json}) passando pelo motor real.
 * Números conferidos com as regras do SRD 5.1.
 */
class Dnd5eTest {

    static final DefinicaoSistema DND5E = carregar();

    /** O mesmo guerreiro da CalculadoraDeFichaFalsa, descrito em valores base. */
    static final Map<String, Object> GUERREIRO_NIVEL_5 = Map.ofEntries(
            Map.entry("nivel", 5), Map.entry("dado_de_vida", 10),
            Map.entry("forca", 16), Map.entry("destreza", 14), Map.entry("constituicao", 15),
            Map.entry("inteligencia", 10), Map.entry("sabedoria", 12), Map.entry("carisma", 8),
            Map.entry("prof_atletismo", true), Map.entry("prof_percepcao", true),
            Map.entry("prof_salvaguarda_forca", true), Map.entry("prof_salvaguarda_constituicao", true),
            // Cota de malha (16, armadura pesada: sem Destreza) + escudo (+2).
            Map.entry("ca_armadura", 16), Map.entry("limite_destreza_ca", 0), Map.entry("bonus_escudo", 2));

    private final AvaliadorDeFicha avaliador = new AvaliadorDeFicha();

    static DefinicaoSistema carregar() {
        try (InputStream entrada = Dnd5eTest.class.getResourceAsStream("/sistemas-embutidos/dnd5e.json")) {
            String json = new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
            return new LeitorDeDefinicao(JsonMapper.builder().build(), new ValidadorDeSistema()).ler(json);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private FichaCalculada calcular(Map<String, ?> base) {
        return avaliador.avaliar(UUID.randomUUID(), DND5E, base);
    }

    private static Map<String, Object> com(Map<String, Object> base, Object... chavesEValores) {
        var resultado = new HashMap<>(base);
        for (int i = 0; i < chavesEValores.length; i += 2) {
            resultado.put((String) chavesEValores[i], chavesEValores[i + 1]);
        }
        return resultado;
    }

    /** A definição real cumpre o contrato que a trilha B usa. */
    @Nested
    class Contrato extends ContratoCalculadoraDnd5eTest {

        private final UUID ficha = UUID.randomUUID();

        @Override
        protected CalculadoraDeFicha calculadora() {
            return fichaId -> avaliador.avaliar(fichaId, DND5E, GUERREIRO_NIVEL_5);
        }

        @Override
        protected UUID fichaDeExemplo() {
            return ficha;
        }
    }

    @Test
    void motorRealDaOsMesmosNumerosDaCalculadoraFalsa() {
        // Garante que trocar a calculadora falsa pela real (#11) não muda nada para a trilha B.
        var falsa = new CalculadoraDeFichaFalsa().calcular(UUID.randomUUID()).todos();
        var real = calcular(GUERREIRO_NIVEL_5);

        falsa.forEach((chave, valor) -> assertThat(real.valor(chave)).as(chave).isEqualTo(valor));
    }

    @Test
    void bonusDeProficienciaPorNivel() {
        assertThat(calcular(com(Map.of(), "nivel", 1)).valor("bonus_proficiencia")).isEqualTo(2);
        assertThat(calcular(com(Map.of(), "nivel", 4)).valor("bonus_proficiencia")).isEqualTo(2);
        assertThat(calcular(com(Map.of(), "nivel", 5)).valor("bonus_proficiencia")).isEqualTo(3);
        assertThat(calcular(com(Map.of(), "nivel", 17)).valor("bonus_proficiencia")).isEqualTo(6);
        assertThat(calcular(com(Map.of(), "nivel", 20)).valor("bonus_proficiencia")).isEqualTo(6);
    }

    @Test
    void especialistaDobraAProficiencia() {
        // Ladino nível 3 (proficiência +2), DES 16, especialista em Furtividade.
        var ladino = calcular(Map.of("nivel", 3, "destreza", 16,
                "prof_furtividade", true, "especialista_furtividade", true, "prof_acrobacia", true));

        assertThat(ladino.valor("furtividade")).isEqualTo(7);   // +3 DES +4 especialista
        assertThat(ladino.valor("acrobacia")).isEqualTo(5);     // +3 DES +2 proficiente
        assertThat(ladino.valor("prestidigitacao")).isEqualTo(3);
    }

    @Test
    void caRespeitaOLimiteDeDestrezaDaArmadura() {
        var semArmadura = calcular(Map.of("destreza", 18));
        var armaduraMedia = calcular(Map.of("destreza", 18, "ca_armadura", 14, "limite_destreza_ca", 2));
        var armaduraPesada = calcular(Map.of("destreza", 18, "ca_armadura", 18, "limite_destreza_ca", 0, "bonus_escudo", 2));

        assertThat(semArmadura.valor("ca")).isEqualTo(14);      // 10 + 4
        assertThat(armaduraMedia.valor("ca")).isEqualTo(16);    // 14 + 2 (limite)
        assertThat(armaduraPesada.valor("ca")).isEqualTo(20);   // 18 + 0 + 2
    }

    @Test
    void pvFixosDoSrd() {
        // Bárbaro nível 1, d12, CON 16: 12 + 3.
        assertThat(calcular(Map.of("dado_de_vida", 12, "constituicao", 16)).valor("pv_max")).isEqualTo(15);
        // Mago nível 3, d6, CON 14: 6 + 2 + 2 × (4 + 2).
        assertThat(calcular(Map.of("nivel", 3, "dado_de_vida", 6, "constituicao", 14)).valor("pv_max")).isEqualTo(20);
        // PV nunca fica abaixo de 1, mesmo com CON muito baixa.
        assertThat(calcular(Map.of("nivel", 3, "dado_de_vida", 6, "constituicao", 1)).valor("pv_max")).isEqualTo(1);
    }

    @Test
    void recursosDePvEDadosDeVida() {
        var guerreiro = calcular(GUERREIRO_NIVEL_5);

        assertThat(guerreiro.valor("recurso_max_pv")).isEqualTo(44);
        assertThat(guerreiro.valor("recurso_max_dados_de_vida")).isEqualTo(5);
    }

    @Test
    void personagemEmBrancoUsaOsPadroes() {
        var ficha = calcular(Map.of());

        assertThat(ficha.valor("mod_forca")).isZero();
        assertThat(ficha.valor("ca")).isEqualTo(10);
        assertThat(ficha.valor("percepcao_passiva")).isEqualTo(10);
        assertThat(ficha.valor("pv_max")).isEqualTo(8);         // d8 + 0
        assertThat(ficha.valor("deslocamento")).isEqualTo(9);
    }

    @Test
    void creditoAoSrdEstaNaDescricao() {
        assertThat(DND5E.descricao()).contains("System Reference Document 5.1", "Creative Commons Attribution 4.0");
    }
}
