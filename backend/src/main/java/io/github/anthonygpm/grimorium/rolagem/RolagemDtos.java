package io.github.anthonygpm.grimorium.rolagem;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Formatos de entrada e saída dos endpoints de rolagens de dados. */
public final class RolagemDtos {

    private RolagemDtos() {
    }

    public record RolarExpressaoRequest(
            @NotBlank @Size(max = 64) String expressao,
            ModoRolagem modo,
            @Size(max = 80) String rotulo,
            Boolean secreta) {

        boolean ehSecreta() {
            return Boolean.TRUE.equals(secreta);
        }
    }

    public record RolarCampoRequest(
            @NotNull UUID fichaId,
            @NotBlank @Size(max = 64) String chave,
            ModoRolagem modo,
            @Min(-10_000) @Max(10_000) Integer bonusExtra,
            @Size(max = 80) String rotulo,
            Boolean secreta,
            @Min(0) @Max(4) Integer controlarPavor,
            Boolean abracarPavor) {

        boolean ehSecreta() {
            return Boolean.TRUE.equals(secreta);
        }
    }

    public record RegistrarRolagemTtsRequest(
            UUID fichaId,
            @Size(max = 64) String chave,
            @Size(max = 64) String expressao,
            ModoRolagem modo,
            @Min(-10_000) @Max(10_000) Integer bonusExtra,
            @NotEmpty @Size(max = 100) List<@NotNull Integer> valoresDados,
            @Size(max = 80) String rotulo,
            Boolean momentoEspecial,
            Boolean secreta,
            @Min(0) @Max(4) Integer controlarPavor,
            Boolean abracarPavor) {

        boolean ehSecreta() {
            return Boolean.TRUE.equals(secreta);
        }

        boolean ehMomentoEspecial() {
            return Boolean.TRUE.equals(momentoEspecial);
        }
    }

    public record AtualizarRolagemRequest(
            @Size(max = 80) String rotulo,
            Boolean momentoEspecial,
            @Size(max = 100) List<@NotNull Integer> valoresDados) {
    }

    public record RolagemResponse(
            UUID id,
            UUID mesaId,
            UUID autorId,
            String autorNome,
            String autorEstiloDados,
            UUID fichaId,
            String chaveCampo,
            String rotulo,
            String expressao,
            ModoRolagem modo,
            OrigemRolagem origem,
            List<GrupoDadosRolados> dadosRolados,
            int modificador,
            int total,
            boolean secreta,
            boolean momentoEspecial,
            Instant criadoEm,
            String critico,
            int pavorPassos,
            boolean pavorAbracado,
            boolean pavorVencido) {
    }
}
