package io.github.anthonygpm.grimorium.encontro;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.github.anthonygpm.grimorium.realtime.PublicadorDaMesa;

/**
 * Envia atualizações do encontro ao tópico WebSocket da mesa somente após o commit no banco.
 */
@Component
public class PublicadorDeEncontro {

    private final PublicadorDaMesa publicador;

    public PublicadorDeEncontro(PublicadorDaMesa publicador) {
        this.publicador = publicador;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoAtualizarEncontro(EncontroAtualizadoEvent evento) {
        publicador.publicar(evento.mesaId(), EncontroService.EVENTO_ATUALIZADO, evento.estado());
    }
}
