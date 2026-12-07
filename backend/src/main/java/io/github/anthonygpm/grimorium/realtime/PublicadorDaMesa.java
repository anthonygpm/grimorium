package io.github.anthonygpm.grimorium.realtime;

import java.time.Instant;
import java.util.UUID;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/** Publica eventos em tempo real no tópico de uma mesa. */
@Service
public class PublicadorDaMesa {

    public static final String PREFIXO_TOPICO_MESA = "/topic/mesas/";

    private final SimpMessagingTemplate mensageria;

    public PublicadorDaMesa(SimpMessagingTemplate mensageria) {
        this.mensageria = mensageria;
    }

    public static String topicoDaMesa(UUID mesaId) {
        return PREFIXO_TOPICO_MESA + mesaId;
    }

    public void publicar(UUID mesaId, String tipo, Object dados) {
        mensageria.convertAndSend(topicoDaMesa(mesaId), new EventoDaMesa(tipo, mesaId, Instant.now(), dados));
    }
}
