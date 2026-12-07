package io.github.anthonygpm.grimorium.ficha;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/**
 * Contrato que QUALQUER calculadora de D&D 5e precisa cumprir.
 * A calculadora falsa cumpre hoje; a calculadora real (#11, com a definição do #7) vai herdar este mesmo teste.
 * Se uma chave sair daqui, a trilha B quebra: por isso as chaves vivem num lugar só.
 */
abstract class ContratoCalculadoraDnd5eTest {

    static final List<String> ATRIBUTOS = List.of(
            "forca", "destreza", "constituicao", "inteligencia", "sabedoria", "carisma");

    static final List<String> PERICIAS = List.of(
            "acrobacia", "arcanismo", "atletismo", "atuacao", "enganacao", "furtividade",
            "historia", "intimidacao", "intuicao", "investigacao", "lidar_com_animais", "medicina",
            "natureza", "percepcao", "persuasao", "prestidigitacao", "religiao", "sobrevivencia");

    static final List<String> GERAIS = List.of(
            "nivel", "bonus_proficiencia", "iniciativa", "ca", "deslocamento",
            "percepcao_passiva", "pv_max", "dados_de_vida_max");

    static List<String> todasAsChaves() {
        var chaves = new ArrayList<String>(GERAIS);
        chaves.addAll(PERICIAS);
        for (String atributo : ATRIBUTOS) {
            chaves.add(atributo);
            chaves.add("mod_" + atributo);
            chaves.add("salvaguarda_" + atributo);
        }
        return chaves;
    }

    protected abstract CalculadoraDeFicha calculadora();

    /** Uma ficha de D&D 5e válida para a implementação testada. */
    protected abstract UUID fichaDeExemplo();

    private FichaCalculada calcular() {
        return calculadora().calcular(fichaDeExemplo());
    }

    @Test
    void devolveTodasAsChavesDocumentadas() {
        assertThat(calcular().todos()).containsKeys(todasAsChaves().toArray(String[]::new));
    }

    @Test
    void valorEPossuiConcordamComTodos() {
        var ficha = calcular();
        ficha.todos().forEach((chave, valor) -> {
            assertThat(ficha.possui(chave)).isTrue();
            assertThat(ficha.valor(chave)).isEqualTo(valor);
        });
    }

    @Test
    void modificadorSegueARegraDoSistema() {
        var ficha = calcular();
        for (String atributo : ATRIBUTOS) {
            int esperado = Math.floorDiv(ficha.valor(atributo) - 10, 2);
            assertThat(ficha.valor("mod_" + atributo)).as("mod_" + atributo).isEqualTo(esperado);
        }
    }

    @Test
    void chaveInexistenteLancaErroEmVezDeZero() {
        var ficha = calcular();

        assertThat(ficha.possui("chave_que_nao_existe")).isFalse();
        assertThatThrownBy(() -> ficha.valor("chave_que_nao_existe"))
                .isInstanceOf(ChaveDesconhecidaException.class)
                .hasMessageContaining("chave_que_nao_existe");
    }

    @Test
    void resultadoEImutavel() {
        var ficha = calcular();

        assertThatThrownBy(() -> ficha.todos().put("pv_max", 999))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void identificaAFichaCalculada() {
        assertThat(calcular().fichaId()).isEqualTo(fichaDeExemplo());
    }
}
