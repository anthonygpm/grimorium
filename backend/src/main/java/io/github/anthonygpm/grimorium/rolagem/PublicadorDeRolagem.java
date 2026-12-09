package io.github.anthonygpm.grimorium.rolagem;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.github.anthonygpm.grimorium.realtime.PublicadorDaMesa;

/**
 * Publica novas rolagens em tempo real após o commit da transação.
 * Rolagens secretas são enviadas exclusivamente para a fila pessoal do mestre,
 * nunca para o tópico público da mesa.
 */
@Component
public class PublicadorDeRolagem {

    public static final String EVENTO_NOVA_ROLAGEM = "NOVA_ROLAGEM";

    private final PublicadorDaMesa publicador;

    public PublicadorDeRolagem(PublicadorDaMesa publicador) {
        this.publicador = publicador;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoCriarRolagem(RolagemCriadaEvent evento) {
        if (evento.secreta()) {
            publicador.publicarParaUsuario(
                    evento.autorId(),
                    evento.mesaId(),
                    EVENTO_NOVA_ROLAGEM,
                    evento.resposta());
            return;
        }
        publicador.publicar(evento.mesaId(), EVENTO_NOVA_ROLAGEM, evento.resposta());
    }
}
