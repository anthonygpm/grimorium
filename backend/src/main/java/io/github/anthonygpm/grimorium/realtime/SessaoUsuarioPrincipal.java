package io.github.anthonygpm.grimorium.realtime;

import java.security.Principal;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;

/**
 * Principal estável para sessões WebSocket/STOMP: {@link #getName()} sempre retorna
 * o UUID do usuário (independentemente de o login ter sido por senha ou Discord),
 * permitindo endereçar {@code /user/queue/...} e localizar sessões por {@code usuarioId}.
 */
public record SessaoUsuarioPrincipal(UsuarioPrincipal usuario) implements Principal {

    @Override
    public String getName() {
        return usuario.getId().toString();
    }
}
