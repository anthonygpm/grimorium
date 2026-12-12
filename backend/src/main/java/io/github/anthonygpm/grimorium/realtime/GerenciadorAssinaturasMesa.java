package io.github.anthonygpm.grimorium.realtime;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.simp.user.SimpSession;
import org.springframework.messaging.simp.user.SimpSubscription;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

import io.github.anthonygpm.grimorium.mesa.MesaExcluidaEvent;
import io.github.anthonygpm.grimorium.mesa.ParticipanteRemovidoEvent;

/**
 * Quando um jogador é removido de uma mesa, envia um aviso em tempo real pela fila
 * pessoal {@code /user/queue/mesas/{id}} e encerra imediatamente todas as assinaturas
 * ativas desse usuário na mesa para que nenhum evento posterior chegue a ele.
 * O mesmo vale para todos os jogadores quando o mestre exclui a mesa.
 */
@Component
public class GerenciadorAssinaturasMesa {

    public static final String EVENTO_REMOVIDO = "PARTICIPANTE_REMOVIDO";

    private final SimpUserRegistry registroUsuarios;
    private final PublicadorDaMesa publicador;
    private final MessageChannel brokerChannel;
    private final ApplicationEventPublisher eventos;

    public GerenciadorAssinaturasMesa(SimpUserRegistry registroUsuarios,
                                      PublicadorDaMesa publicador,
                                      @Qualifier("brokerChannel") MessageChannel brokerChannel,
                                      ApplicationEventPublisher eventos) {
        this.registroUsuarios = registroUsuarios;
        this.publicador = publicador;
        this.brokerChannel = brokerChannel;
        this.eventos = eventos;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoRemoverParticipante(ParticipanteRemovidoEvent evento) {
        expulsar(evento.usuarioId(), evento.mesaId(), "Você foi removido desta mesa pelo mestre.");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoExcluirMesa(MesaExcluidaEvent evento) {
        String motivo = "A mesa \"" + evento.nome() + "\" foi excluída pelo mestre.";
        for (UUID usuarioId : evento.participantes()) {
            expulsar(usuarioId, evento.mesaId(), motivo);
        }
    }

    private void expulsar(UUID usuarioId, UUID mesaId, String motivo) {
        publicador.publicarParaUsuario(usuarioId, mesaId, EVENTO_REMOVIDO, Map.of("motivo", motivo));

        SimpUser simpUser = registroUsuarios.getUser(usuarioId.toString());
        if (simpUser == null) {
            return;
        }

        String topico = PublicadorDaMesa.topicoDaMesa(mesaId);
        String filaUsuario = PublicadorDaMesa.destinoFilaUsuario(mesaId);

        record AssinaturaAlvo(String sessaoId, String assinaturaId) {}

        List<AssinaturaAlvo> alvos = new ArrayList<>();
        for (SimpSession sessao : simpUser.getSessions()) {
            for (SimpSubscription assinatura : sessao.getSubscriptions()) {
                String destino = assinatura.getDestination();
                if (topico.equals(destino) || filaUsuario.equals(destino)) {
                    alvos.add(new AssinaturaAlvo(sessao.getId(), assinatura.getId()));
                }
            }
        }

        for (AssinaturaAlvo alvo : alvos) {
            StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.UNSUBSCRIBE);
            accessor.setSessionId(alvo.sessaoId());
            accessor.setSubscriptionId(alvo.assinaturaId());
            accessor.setUser(simpUser.getPrincipal());
            accessor.setLeaveMutable(true);

            Message<byte[]> mensagem = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
            brokerChannel.send(mensagem);
            eventos.publishEvent(new SessionUnsubscribeEvent(this, mensagem, simpUser.getPrincipal()));
        }
    }
}
