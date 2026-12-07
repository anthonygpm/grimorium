package io.github.anthonygpm.grimorium.sistema;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Derivado;

/**
 * Ordena os derivados para que cada um seja calculado depois de tudo de que depende
 * (ordenação topológica por busca em profundidade), ou encontra uma dependência circular.
 */
public final class OrdemDeCalculo {

    private OrdemDeCalculo() {
    }

    /** Resultado: a ordem, ou o ciclo encontrado (ex.: [a, b, a]). */
    public record Resultado(List<Derivado> ordem, Optional<Ciclo> ciclo) {
    }

    /** Ciclo de dependência; {@code indice} é a posição, em "derivados", do primeiro derivado do ciclo. */
    public record Ciclo(int indice, List<String> caminho) {

        public String descricao() {
            return String.join(" → ", caminho);
        }
    }

    private enum Estado { VISITANDO, CONCLUIDO }

    public static Resultado calcular(List<Derivado> derivados) {
        Map<String, Derivado> porChave = new LinkedHashMap<>();
        Map<String, Integer> indices = new HashMap<>();
        for (int i = 0; i < derivados.size(); i++) {
            Derivado derivado = derivados.get(i);
            if (derivado != null && derivado.chave() != null && derivado.formula() != null) {
                porChave.putIfAbsent(derivado.chave(), derivado);
                indices.putIfAbsent(derivado.chave(), i);
            }
        }

        var busca = new Busca(porChave);
        for (String chave : porChave.keySet()) {
            List<String> ciclo = busca.visitar(chave);
            if (ciclo != null) {
                return new Resultado(List.of(), Optional.of(new Ciclo(indices.get(ciclo.getFirst()), ciclo)));
            }
        }
        return new Resultado(busca.ordem, Optional.empty());
    }

    private static final class Busca {
        private final Map<String, Derivado> porChave;
        private final Map<String, Estado> estados = new HashMap<>();
        private final List<String> pilha = new ArrayList<>();
        private final List<Derivado> ordem = new ArrayList<>();

        Busca(Map<String, Derivado> porChave) {
            this.porChave = porChave;
        }

        /** Devolve o caminho do ciclo, se houver; senão {@code null}. */
        List<String> visitar(String chave) {
            Estado estado = estados.get(chave);
            if (estado == Estado.CONCLUIDO) {
                return null;
            }
            if (estado == Estado.VISITANDO) {
                var ciclo = new ArrayList<>(pilha.subList(pilha.indexOf(chave), pilha.size()));
                ciclo.add(chave);
                return ciclo;
            }
            estados.put(chave, Estado.VISITANDO);
            pilha.add(chave);
            Derivado derivado = porChave.get(chave);
            for (String dependencia : Formulas.variaveis(derivado.formula())) {
                // Campos (valores base) não são derivados: não têm dependências.
                if (porChave.containsKey(dependencia)) {
                    List<String> ciclo = visitar(dependencia);
                    if (ciclo != null) {
                        return ciclo;
                    }
                }
            }
            pilha.removeLast();
            estados.put(chave, Estado.CONCLUIDO);
            ordem.add(derivado);
            return null;
        }
    }
}
