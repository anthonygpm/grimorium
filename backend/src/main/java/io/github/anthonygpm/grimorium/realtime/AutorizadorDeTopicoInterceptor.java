package io.github.anthonygpm.grimorium.realtime;

import java.security.Principal;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;
import io.github.anthonygpm.grimorium.mesa.ParticipacaoRepository;

/**
 * Garante que apenas usuários autenticados e participantes da mesa
 * consigam assinar os tópicos dessa mesa via STOMP.
 */
@Component
public class AutorizadorDeTopicoInterceptor implements ChannelInterceptor {

    private static final Pattern DESTINO_MESA =
            Pattern.compile("^/(?:topic|user/queue)/mesas/([0-9a-fA-F-]{36})$");

    private final ParticipacaoRepository participacoes;

    public AutorizadorDeTopicoInterceptor(ParticipacaoRepository participacoes) {
        this.participacoes = participacoes;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (accessor.getCommand() == StompCommand.SUBSCRIBE) {
            UsuarioPrincipal usuario = exigirUsuario(accessor, message);
            UUID mesaId = extrairMesaId(accessor.getDestination(), message);
            if (participacoes.buscarNaMesa(mesaId, usuario.getId()).isEmpty()) {
                throw new MessageDeliveryException(message, "Acesso negado ao tópico da mesa.");
            }
        } else if (accessor.getCommand() == StompCommand.SEND) {
            exigirUsuario(accessor, message);
            String destino = accessor.getDestination();
            if (destino == null || !destino.startsWith("/app/")) {
                throw new MessageDeliveryException(message, "Destino não permitido.");
            }
        }

        return message;
    }

    private static UsuarioPrincipal exigirUsuario(StompHeaderAccessor accessor, Message<?> message) {
        Principal user = accessor.getUser();
        if (user instanceof SessaoUsuarioPrincipal sessao) {
            return sessao.usuario();
        }
        if (user instanceof Authentication auth && auth.getPrincipal() instanceof UsuarioPrincipal principal) {
            return principal;
        }
        throw new MessageDeliveryException(message, "Autenticação obrigatória.");
    }

    private static UUID extrairMesaId(String destino, Message<?> message) {
        if (destino == null) {
            throw new MessageDeliveryException(message, "Destino não permitido.");
        }
        Matcher matcher = DESTINO_MESA.matcher(destino);
        if (!matcher.matches()) {
            throw new MessageDeliveryException(message, "Destino não permitido.");
        }
        try {
            return UUID.fromString(matcher.group(1));
        } catch (IllegalArgumentException e) {
            throw new MessageDeliveryException(message, "Destino não permitido.");
        }
    }
}
