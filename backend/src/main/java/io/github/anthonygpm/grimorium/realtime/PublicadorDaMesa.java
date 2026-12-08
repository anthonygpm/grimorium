package io.github.anthonygpm.grimorium.realtime;

import java.time.Instant;
import java.util.UUID;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/** Publica eventos em tempo real no tópico de uma mesa ou na fila pessoal de um participante. */
@Service
public class PublicadorDaMesa {

    public static final String PREFIXO_TOPICO_MESA = "/topic/mesas/";
    public static final String PREFIXO_FILA_MESA = "/queue/mesas/";

    private final SimpMessagingTemplate mensageria;

    public PublicadorDaMesa(SimpMessagingTemplate mensageria) {
        this.mensageria = mensageria;
    }

    public static String topicoDaMesa(UUID mesaId) {
        return PREFIXO_TOPICO_MESA + mesaId;
    }

    public static String filaDaMesa(UUID mesaId) {
        return PREFIXO_FILA_MESA + mesaId;
    }

    public static String destinoFilaUsuario(UUID mesaId) {
        return "/user" + PREFIXO_FILA_MESA + mesaId;
    }

    public void publicar(UUID mesaId, String tipo, Object dados) {
        mensageria.convertAndSend(topicoDaMesa(mesaId), new EventoDaMesa(tipo, mesaId, Instant.now(), dados));
    }

    public void publicarParaUsuario(UUID usuarioId, UUID mesaId, String tipo, Object dados) {
        mensageria.convertAndSendToUser(
                usuarioId.toString(),
                filaDaMesa(mesaId),
                new EventoDaMesa(tipo, mesaId, Instant.now(), dados));
    }
}
