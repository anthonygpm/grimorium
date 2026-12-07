package io.github.anthonygpm.grimorium.mesa;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Formatos de entrada e saída dos endpoints de mesas. */
public final class MesaDtos {

    private MesaDtos() {
    }

    public record CriarMesaRequest(
            @NotBlank @Size(min = 2, max = 80) String nome,
            @NotBlank @Size(min = 2, max = 40)
            @Pattern(regexp = "^[a-z0-9-]+$", message = "Use apenas letras minúsculas, números e hífen.")
            String sistema) {
    }

    public record MesaResumoResponse(
            UUID id,
            String nome,
            String sistema,
            Papel papel,
            Instant criadoEm) {

        static MesaResumoResponse de(Participacao participacao) {
            Mesa mesa = participacao.getMesa();
            return new MesaResumoResponse(
                    mesa.getId(),
                    mesa.getNome(),
                    mesa.getSistemaSlug(),
                    participacao.getPapel(),
                    mesa.getCriadoEm());
        }
    }

    public record ParticipanteResponse(
            UUID usuarioId,
            String nomeExibicao,
            Papel papel,
            Instant entrouEm) {

        static ParticipanteResponse de(Participacao participacao) {
            return new ParticipanteResponse(
                    participacao.getUsuario().getId(),
                    participacao.getUsuario().getNomeExibicao(),
                    participacao.getPapel(),
                    participacao.getEntrouEm());
        }
    }

    public record MesaDetalheResponse(
            UUID id,
            String nome,
            String sistema,
            Papel meuPapel,
            Instant criadoEm,
            List<ParticipanteResponse> participantes) {
    }

    public record ConviteResponse(boolean ativo, String token, Instant criadoEm) {

        static ConviteResponse ativo(Convite convite) {
            return new ConviteResponse(true, convite.getToken(), convite.getCriadoEm());
        }

        static ConviteResponse inativo() {
            return new ConviteResponse(false, null, null);
        }
    }

    public record ConvitePublicoResponse(String mesaNome, String sistema) {
    }
}
