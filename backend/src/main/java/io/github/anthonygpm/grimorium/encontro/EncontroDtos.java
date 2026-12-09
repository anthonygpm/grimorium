package io.github.anthonygpm.grimorium.encontro;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Contratos de entrada e saída da API de encontros e ordem de iniciativa.
 */
public final class EncontroDtos {

    private EncontroDtos() {
    }

    public record IniciarEncontroRequest(
            @Size(max = 80, message = "O nome do encontro deve ter no máximo 80 caracteres.")
            String nome,

            @Valid
            @Size(max = 50, message = "Máximo de 50 combatentes iniciais por encontro.")
            List<AdicionarCombatenteRequest> combatentes,

            Boolean ordenarPorIniciativa) {

        public boolean deveOrdenarPorIniciativa() {
            return ordenarPorIniciativa == null || ordenarPorIniciativa;
        }
    }

    public record AdicionarCombatenteRequest(
            UUID fichaId,

            @Size(max = 80, message = "O nome do combatente deve ter no máximo 80 caracteres.")
            String nome,

            Boolean npc,
            Boolean rolarIniciativa,

            @Min(value = -1000, message = "Iniciativa muito baixa.")
            @Max(value = 10_000, message = "Iniciativa máxima é 10000.")
            Integer iniciativa,

            @Min(value = -1000, message = "Bônus de iniciativa muito baixo.")
            @Max(value = 1000, message = "Bônus máximo de iniciativa é 1000.")
            Integer bonusIniciativa,

            Boolean manterOrdemManual) {

        public boolean ehNpc() {
            return Boolean.TRUE.equals(npc);
        }

        public boolean deveRolarIniciativa() {
            return Boolean.TRUE.equals(rolarIniciativa);
        }

        public boolean deveManterOrdemManual() {
            return Boolean.TRUE.equals(manterOrdemManual);
        }
    }

    public record ReordenarCombatentesRequest(
            @NotEmpty(message = "Informe a ordem dos combatentes.")
            List<@NotNull(message = "ID de combatente inválido.") UUID> combatenteIds) {
    }

    public record CombatenteResponse(
            UUID id,
            UUID fichaId,
            String nome,
            boolean npc,
            int iniciativa,
            int bonusIniciativa,
            int ordem,
            boolean turnoAtual) {
    }

    public record EncontroResponse(
            UUID id,
            UUID mesaId,
            String nome,
            int rodada,
            int indiceTurno,
            UUID combatenteAtualId,
            Instant criadoEm,
            List<CombatenteResponse> combatentes) {
    }

    public record EncontroEstadoResponse(
            boolean ativo,
            EncontroResponse encontro) {

        public static EncontroEstadoResponse inativo() {
            return new EncontroEstadoResponse(false, null);
        }

        public static EncontroEstadoResponse ativo(EncontroResponse encontro) {
            return new EncontroEstadoResponse(true, encontro);
        }
    }
}
