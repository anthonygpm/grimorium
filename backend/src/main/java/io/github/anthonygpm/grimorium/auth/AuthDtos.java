package io.github.anthonygpm.grimorium.auth;

import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Formatos de entrada e saída dos endpoints de autenticação. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record CadastroRequest(
            @NotBlank @Size(min = 2, max = 40) String nomeExibicao,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 72) String senha) {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String senha) {
    }

    public record UsuarioResponse(UUID id, String nomeExibicao, String email) {

        static UsuarioResponse de(UsuarioPrincipal principal) {
            return new UsuarioResponse(principal.getId(), principal.getNomeExibicao(), principal.getEmail());
        }
    }

    public record ProvedoresResponse(boolean senha, boolean discord) {
    }
}
