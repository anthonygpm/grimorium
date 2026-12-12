package io.github.anthonygpm.grimorium.ficha;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ezylang.evalex.EvaluationException;
import com.ezylang.evalex.Expression;
import com.ezylang.evalex.data.EvaluationValue;
import com.ezylang.evalex.parser.ParseException;

import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema;
import io.github.anthonygpm.grimorium.sistema.ExpressaoDeRolagem;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Campo;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Derivado;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Recurso;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.TipoCampo;
import io.github.anthonygpm.grimorium.sistema.OrdemDeCalculo;

/**
 * Motor de regras: aplica as fórmulas de um sistema aos valores base de uma ficha.
 *
 * <p>Regras de cálculo:
 * <ul>
 *   <li>Campo sem valor base usa o padrão da definição; sem padrão, 0 ou false.</li>
 *   <li>Resultados fracionários são arredondados <b>para baixo</b> (regra padrão do D&D e
 *       de Ordem Paranormal). Ex.: 7 / 2 = 3, -1 / 2 = -1.</li>
 *   <li>Resultados booleanos viram 1 (verdadeiro) ou 0 (falso).</li>
 *   <li>Valores fora de min/max não impedem o cálculo: avisos são responsabilidade da #13.</li>
 * </ul>
 *
 * <p>A definição precisa ter passado pelo {@code ValidadorDeSistema}; aqui não se repetem
 * as checagens de estrutura.
 */
@Component
public class AvaliadorDeFicha {

    public FichaCalculada avaliar(UUID fichaId, DefinicaoSistema sistema, Map<String, ?> valoresBase) {
        Map<String, Object> variaveis = new HashMap<>();
        Map<String, Integer> resultado = new HashMap<>();

        for (Campo campo : sistema.campos()) {
            Object valor = valorDoCampo(campo, valoresBase.get(campo.chave()));
            variaveis.put(campo.chave(), valor);
            resultado.put(campo.chave(), valor instanceof Boolean b ? (b ? 1 : 0) : (Integer) valor);
        }

        var ordem = OrdemDeCalculo.calcular(sistema.derivados());
        ordem.ciclo().ifPresent(ciclo -> {
            throw new ErroDeCalculoException(ciclo.caminho().getFirst(), "dependência circular: " + ciclo.descricao());
        });
        for (Derivado derivado : ordem.ordem()) {
            int valor = calcular(derivado.chave(), derivado.formula(), variaveis);
            variaveis.put(derivado.chave(), valor);
            resultado.put(derivado.chave(), valor);
        }

        for (Recurso recurso : sistema.recursos()) {
            resultado.put(recurso.chaveDoMaximo(), calcular(recurso.chaveDoMaximo(), recurso.maximo(), variaveis));
        }

        // Rolagens declaradas pelo sistema, já com os valores desta ficha (ex.: 1d{fisico}+1d{luta} -> 1d8+1d6).
        Map<String, String> rolagens = new HashMap<>();
        for (Campo campo : sistema.campos()) {
            if (campo.rolagem() != null) {
                rolagens.put(campo.chave(), ExpressaoDeRolagem.resolver(campo.rolagem(), resultado));
            }
        }
        for (Derivado derivado : sistema.derivados()) {
            if (derivado.rolagem() != null) {
                rolagens.put(derivado.chave(), ExpressaoDeRolagem.resolver(derivado.rolagem(), resultado));
            }
        }

        // Dado de pavor: rola junto nos testes quando a ficha tem um (2 faces ou mais).
        Map<String, Integer> pavorPorTeste = new HashMap<>();
        if (sistema.dadoDePavor() != null) {
            Integer faces = resultado.get(sistema.dadoDePavor().campo());
            if (faces != null && faces >= 2) {
                for (Campo campo : sistema.campos()) {
                    if (campo.ehTeste() && campo.rolagem() != null) {
                        pavorPorTeste.put(campo.chave(), faces);
                    }
                }
                for (Derivado derivado : sistema.derivados()) {
                    if (derivado.ehTeste() && derivado.rolagem() != null) {
                        pavorPorTeste.put(derivado.chave(), faces);
                    }
                }
            }
        }

        return new ValoresCalculados(fichaId, resultado, rolagens, pavorPorTeste);
    }

    private static Object valorDoCampo(Campo campo, Object informado) {
        if (campo.tipo() == TipoCampo.BOOLEANO) {
            Object valor = informado != null ? informado : campo.padrao();
            if (valor == null) {
                return false;
            }
            if (!(valor instanceof Boolean)) {
                throw new ValorBaseInvalidoException(campo.chave(), "precisa ser true ou false");
            }
            return valor;
        }
        Object valor = informado != null ? informado : campo.padrao();
        if (valor == null) {
            return 0;
        }
        if (!(valor instanceof Integer)) {
            throw new ValorBaseInvalidoException(campo.chave(), "precisa ser um número inteiro");
        }
        return valor;
    }

    private static int calcular(String chave, String formula, Map<String, Object> variaveis) {
        EvaluationValue valor;
        try {
            valor = new Expression(formula).withValues(variaveis).evaluate();
        } catch (EvaluationException | ParseException e) {
            throw new ErroDeCalculoException(chave, e.getMessage());
        }
        if (valor.isBooleanValue()) {
            return valor.getBooleanValue() ? 1 : 0;
        }
        if (!valor.isNumberValue()) {
            throw new ErroDeCalculoException(chave, "o resultado não é um número");
        }
        BigDecimal numero = valor.getNumberValue().setScale(0, RoundingMode.FLOOR);
        try {
            return numero.intValueExact();
        } catch (ArithmeticException e) {
            throw new ErroDeCalculoException(chave, "o resultado é grande demais");
        }
    }
}
