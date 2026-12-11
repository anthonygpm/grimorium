package io.github.anthonygpm.grimorium.rolagem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

import org.junit.jupiter.api.Test;

import io.github.anthonygpm.grimorium.erro.RequisicaoInvalidaException;

/** Testes unitários do parser e motor de rolagens sem subir o Spring. */
class MotorDeRolagemTest {

    private static MotorDeRolagem motorCom(Integer... sequencia) {
        Queue<Integer> fila = new ArrayDeque<>(List.of(sequencia));
        return new MotorDeRolagem(lados -> fila.remove());
    }

    @Test
    void rolaExpressaoSimplesEComposta() {
        var simples = motorCom(14).rolarExpressao("1d20 + 5", ModoRolagem.NORMAL);
        assertThat(simples.expressaoNormalizada()).isEqualTo("1d20+5");
        assertThat(simples.modificador()).isEqualTo(5);
        assertThat(simples.total()).isEqualTo(19);
        assertThat(simples.grupos()).singleElement().satisfies(g -> {
            assertThat(g.lados()).isEqualTo(20);
            assertThat(g.valores()).containsExactly(14);
            assertThat(g.escolhidos()).containsExactly(14);
        });

        var abreviada = motorCom(11).rolarExpressao("D20", null);
        assertThat(abreviada.expressaoNormalizada()).isEqualTo("1d20");
        assertThat(abreviada.total()).isEqualTo(11);

        var doisDados = motorCom(3, 5).rolarExpressao("2d6", ModoRolagem.NORMAL);
        assertThat(doisDados.total()).isEqualTo(8);

        var composta = motorCom(6, 4).rolarExpressao("1d8 + 1d4 - 2", ModoRolagem.NORMAL);
        assertThat(composta.expressaoNormalizada()).isEqualTo("1d8+1d4-2");
        assertThat(composta.modificador()).isEqualTo(-2);
        assertThat(composta.total()).isEqualTo(8);
    }

    @Test
    void vantagemEscolheMaiorEDesvantagemEscolheMenor() {
        var vantagem = motorCom(4, 17).rolarExpressao("1d20+3", ModoRolagem.VANTAGEM);
        assertThat(vantagem.total()).isEqualTo(20);
        assertThat(vantagem.grupos().getFirst().valores()).containsExactly(4, 17);
        assertThat(vantagem.grupos().getFirst().escolhidos()).containsExactly(17);

        var desvantagem = motorCom(18, 5).rolarExpressao("1d20+3", ModoRolagem.DESVANTAGEM);
        assertThat(desvantagem.total()).isEqualTo(8);
        assertThat(desvantagem.grupos().getFirst().valores()).containsExactly(18, 5);
        assertThat(desvantagem.grupos().getFirst().escolhidos()).containsExactly(5);
    }

    @Test
    void rejeitaExpressoesInvalidasOuForaDosLimites() {
        var motor = new MotorDeRolagem(lados -> 1);

        assertThatThrownBy(() -> motor.rolarExpressao("", ModoRolagem.NORMAL))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.rolarExpressao("abc", ModoRolagem.NORMAL))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.rolarExpressao("1d20+", ModoRolagem.NORMAL))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.rolarExpressao("5+3", ModoRolagem.NORMAL))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.rolarExpressao("2d6", ModoRolagem.VANTAGEM))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.rolarExpressao("-1d20", ModoRolagem.DESVANTAGEM))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.rolarExpressao("101d6", ModoRolagem.NORMAL))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.rolarExpressao("1d1", ModoRolagem.NORMAL))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.rolarExpressao("1d1001", ModoRolagem.NORMAL))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.rolarExpressao("1d20+10001", ModoRolagem.NORMAL))
                .isInstanceOf(RequisicaoInvalidaException.class);
    }

    @Test
    void registraValoresManuaisEValidaIntervaloDoDado() {
        var motor = new MotorDeRolagem(lados -> 1);

        var simples = motor.registrarValoresManuais("2d6+3", ModoRolagem.NORMAL, List.of(4, 6));
        assertThat(simples.expressaoNormalizada()).isEqualTo("2d6+3");
        assertThat(simples.modificador()).isEqualTo(3);
        assertThat(simples.total()).isEqualTo(13);
        assertThat(simples.grupos().getFirst().valores()).containsExactly(4, 6);

        var vantagem = motor.registrarD20Manual(5, ModoRolagem.VANTAGEM, List.of(7, 19));
        assertThat(vantagem.total()).isEqualTo(24);
        assertThat(vantagem.grupos().getFirst().escolhidos()).containsExactly(19);

        var desvantagem = motor.registrarD20Manual(-1, ModoRolagem.DESVANTAGEM, List.of(16, 3));
        assertThat(desvantagem.total()).isEqualTo(2);
        assertThat(desvantagem.grupos().getFirst().escolhidos()).containsExactly(3);

        // Valor maior que faces do dado (ex.: 25 num d20) ou <= 0 deve ser recusado
        assertThatThrownBy(() -> motor.registrarValoresManuais("1d20", ModoRolagem.NORMAL, List.of(25)))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.registrarValoresManuais("1d20", ModoRolagem.NORMAL, List.of(0)))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> motor.registrarValoresManuais("2d6", ModoRolagem.NORMAL, List.of(4)))
                .isInstanceOf(RequisicaoInvalidaException.class);
    }
}
