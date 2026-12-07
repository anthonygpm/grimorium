package io.github.anthonygpm.grimorium.ficha;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class CalculadoraDeFichaFalsaTest extends ContratoCalculadoraDnd5eTest {

    private final UUID ficha = UUID.randomUUID();

    @Override
    protected CalculadoraDeFicha calculadora() {
        return new CalculadoraDeFichaFalsa();
    }

    @Override
    protected UUID fichaDeExemplo() {
        return ficha;
    }

    /** Números conferidos à mão para o guerreiro nível 5 descrito na classe. */
    @Test
    void guerreiroNivel5TemOsNumerosEsperados() {
        var guerreiro = calculadora().calcular(ficha);

        assertThat(guerreiro.valor("mod_forca")).isEqualTo(3);
        assertThat(guerreiro.valor("mod_carisma")).isEqualTo(-1);
        assertThat(guerreiro.valor("atletismo")).isEqualTo(6);        // +3 FOR +3 prof
        assertThat(guerreiro.valor("acrobacia")).isEqualTo(2);        // +2 DES, sem prof
        assertThat(guerreiro.valor("salvaguarda_constituicao")).isEqualTo(5);
        assertThat(guerreiro.valor("percepcao_passiva")).isEqualTo(14);
        assertThat(guerreiro.valor("pv_max")).isEqualTo(44);          // 12 + 4 × 8
    }

    @Test
    void modificadorArredondaParaBaixoComAtributoImpar() {
        assertThat(CalculadoraDeFichaFalsa.modificador(9)).isEqualTo(-1);
        assertThat(CalculadoraDeFichaFalsa.modificador(15)).isEqualTo(2);
        assertThat(CalculadoraDeFichaFalsa.modificador(1)).isEqualTo(-5);
    }
}
