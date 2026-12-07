package io.github.anthonygpm.grimorium.realtime;

import java.time.Instant;
import java.util.UUID;

/** Envelope padrão de eventos publicados nos tópicos de mesa. */
public record EventoDaMesa(String tipo, UUID mesaId, Instant ocorridoEm, Object dados) {
}
