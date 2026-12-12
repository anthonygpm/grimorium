package io.github.anthonygpm.grimorium.ficha;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Formatos de entrada e saída das fichas. */
public final class FichaDtos {

    private FichaDtos() {
    }

    /**
     * @param donoId só o mestre informa: nulo cria um NPC; um participante cria a ficha desse jogador.
     *               Para o jogador, a ficha é sempre dele.
     * @param valoresBase opcional; campos ausentes usam o padrão do sistema
     */
    /** @param personagem chave de um personagem pronto do sistema: a ficha nasce com a foto dele */
    public record CriarFichaRequest(
            @NotBlank @Size(max = 80) String nome,
            UUID donoId,
            Map<String, Object> valoresBase,
            @Size(max = 50) String personagem) {
    }

    /** Substitui nome e valores base de uma vez (campos ausentes voltam ao padrão do sistema). */
    /** @param donoId participante da mesa que passa a ser dono; null = vira NPC do mestre */
    public record TrocarDonoRequest(UUID donoId) {
    }

    public record AtualizarFichaRequest(
            @NotBlank @Size(max = 80) String nome,
            @NotNull Map<String, Object> valoresBase) {
    }

    /** Valores base para pré-visualizar o cálculo, sem salvar. */
    public record PreVisualizarRequest(Map<String, Object> valoresBase) {
    }

    /**
     * @param valoresBase o que foi escolhido para a ficha (só os campos informados)
     * @param calculados todos os valores da ficha, já com as fórmulas do sistema aplicadas
     */
    public record FichaResponse(
            UUID id,
            UUID mesaId,
            UUID donoId,
            String nome,
            String sistema,
            Map<String, Object> valoresBase,
            Map<String, Integer> calculados,
            Instant atualizadoEm,
            Long fotoVersao) {
    }
}
