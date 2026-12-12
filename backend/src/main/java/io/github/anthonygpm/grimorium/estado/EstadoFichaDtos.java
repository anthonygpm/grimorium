package io.github.anthonygpm.grimorium.estado;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Formatos de entrada e saída do estado ao vivo das fichas na mesa. */
public final class EstadoFichaDtos {

    private EstadoFichaDtos() {
    }

    /**
     * Atalho para criar uma ficha só com nome (valores padrão do sistema) pela tela da mesa.
     * Cria a ficha de verdade em {@code /fichas}; o id nunca vem do cliente.
     */
    public record CriarEstadoFichaRequest(
            @NotBlank @Size(min = 1, max = 80) String nomePersonagem,
            UUID donoId) {
    }

    public record AlteracaoValorRequest(@Min(1) @Max(10_000) int valor) {
    }

    public record PvTemporarioRequest(@Min(0) @Max(10_000) int valor) {
    }

    public record RecursoGastoRequest(@Min(0) int gasto) {
    }

    public record RecursoEstadoResponse(String chave, int gasto, int disponivel, int maximo) {
    }

    public record EstadoFichaResponse(
            UUID fichaId,
            UUID mesaId,
            UUID donoId,
            String nomePersonagem,
            int pvAtual,
            int pvMaximo,
            int pvTemporario,
            List<RecursoEstadoResponse> recursos,
            Instant atualizadoEm,
            Long fotoVersao,
            Integer dadoDePavor) {
    }
}
