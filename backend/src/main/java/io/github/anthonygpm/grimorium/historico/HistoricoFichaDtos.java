package io.github.anthonygpm.grimorium.historico;

import java.time.Instant;
import java.util.UUID;

/** Formatos de saída do histórico de alterações das fichas. */
public final class HistoricoFichaDtos {

    private HistoricoFichaDtos() {
    }

    public record RegistroAlteracaoFichaResponse(
            UUID id,
            UUID mesaId,
            UUID fichaId,
            UUID autorId,
            String autorNome,
            TipoAlteracaoFicha tipo,
            String campo,
            String valorAnterior,
            String valorNovo,
            String detalhe,
            Instant ocorridoEm) {
    }
}
