package io.github.anthonygpm.grimorium.rolagem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Critico;

/**
 * Críticos de um teste pela regra do sistema (ex.: Ordem Paranormal 2). Conta todos os dados
 * rolados, inclusive os anulados pelo dado de pavor ("Apenas em Testes": o pavor só anula na
 * soma). O dado de pavor em si não conta, a não ser que tenha virado dado bônus.
 */
public final class Criticos {

    public static final String SUCESSO = "SUCESSO";
    public static final String FALHA = "FALHA";

    private Criticos() {
    }

    /**
     * @return {@link #SUCESSO}, {@link #FALHA} ou nulo. Dois ou mais dados iguais e altos ganham de
     *         tudo; senão, todos em 1, ou o pavor anular todos os dados, é falha crítica.
     */
    public static String avaliar(Critico regra, List<GrupoDadosRolados> grupos) {
        List<Integer> dados = new ArrayList<>();
        int doTeste = 0;
        int mantidos = 0;
        boolean temPavorQueAnula = false;
        for (GrupoDadosRolados grupo : grupos) {
            if (grupo.pavor() && grupo.sinal() == 0) {
                temPavorQueAnula = true;
                continue;
            }
            if (grupo.sinal() > 0) {
                dados.addAll(grupo.valores());
                if (!grupo.pavor()) {
                    doTeste += grupo.valores().size();
                    mantidos += grupo.escolhidos().size();
                }
            }
        }
        if (dados.isEmpty()) {
            return null;
        }
        if (regra != null) {
            List<Integer> contados = new ArrayList<>(dados);
            if (regra.descartarMenorCom() != null && contados.size() >= regra.descartarMenorCom()) {
                contados.remove(Collections.min(contados));
            }
            if (regra.iguaisMinimo() != null) {
                Map<Integer, Integer> vezes = new HashMap<>();
                for (int valor : contados) {
                    if (valor >= regra.iguaisMinimo() && vezes.merge(valor, 1, Integer::sum) >= 2) {
                        return SUCESSO;
                    }
                }
            }
            if (Boolean.TRUE.equals(regra.falhaTodosUm()) && contados.stream().allMatch(v -> v == 1)) {
                return FALHA;
            }
        }
        return temPavorQueAnula && doTeste > 0 && mantidos == 0 ? FALHA : null;
    }
}
