package io.github.anthonygpm.grimorium.auth;

import java.util.UUID;

import io.github.anthonygpm.grimorium.usuario.Usuario;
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

    /** @param estiloDados estilo dos dados escolhido (um de {@code EstilosDeDado.TODOS}) */
    public record UsuarioResponse(UUID id, String nomeExibicao, String email, String estiloDados) {

        static UsuarioResponse de(Usuario usuario) {
            return new UsuarioResponse(usuario.getId(), usuario.getNomeExibicao(), usuario.getEmail(),
                    usuario.getEstiloDados());
        }
    }

    public record EstiloDadosRequest(@NotBlank String estilo) {
    }

    public record ProvedoresResponse(boolean senha, boolean discord) {
    }
}
