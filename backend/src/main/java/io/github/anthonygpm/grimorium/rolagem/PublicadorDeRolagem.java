package io.github.anthonygpm.grimorium.rolagem;

import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.github.anthonygpm.grimorium.realtime.PublicadorDaMesa;

/**
 * Publica criações, edições e remoções de rolagens em tempo real após o commit da transação.
 * Rolagens secretas são enviadas exclusivamente para a fila pessoal do mestre,
 * nunca para o tópico público da mesa.
 */
@Component
public class PublicadorDeRolagem {

    public static final String EVENTO_NOVA_ROLAGEM = "NOVA_ROLAGEM";
    public static final String EVENTO_ROLAGEM_ATUALIZADA = "ROLAGEM_ATUALIZADA";
    public static final String EVENTO_ROLAGEM_REMOVIDA = "ROLAGEM_REMOVIDA";

    private final PublicadorDaMesa publicador;

    public PublicadorDeRolagem(PublicadorDaMesa publicador) {
        this.publicador = publicador;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoCriarRolagem(RolagemCriadaEvent evento) {
        enviar(evento.mesaId(), evento.autorId(), evento.secreta(), EVENTO_NOVA_ROLAGEM, evento.resposta());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoAtualizarRolagem(RolagemAtualizadaEvent evento) {
        enviar(evento.mesaId(), evento.autorId(), evento.secreta(), EVENTO_ROLAGEM_ATUALIZADA, evento.resposta());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoRemoverRolagem(RolagemRemovidaEvent evento) {
        enviar(evento.mesaId(), evento.autorId(), evento.secreta(), EVENTO_ROLAGEM_REMOVIDA,
                Map.of("id", evento.rolagemId()));
    }

    private void enviar(UUID mesaId, UUID autorId, boolean secreta, String tipo, Object payload) {
        if (secreta) {
            publicador.publicarParaUsuario(autorId, mesaId, tipo, payload);
            return;
        }
        publicador.publicar(mesaId, tipo, payload);
    }
}
