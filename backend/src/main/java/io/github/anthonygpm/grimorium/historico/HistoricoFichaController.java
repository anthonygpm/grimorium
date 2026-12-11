package io.github.anthonygpm.grimorium.historico;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;
import io.github.anthonygpm.grimorium.historico.HistoricoFichaDtos.RegistroAlteracaoFichaResponse;

/** Endpoint restrito ao mestre para consulta do histórico de alterações de uma ficha. */
@RestController
@RequestMapping("/api/mesas/{mesaId}/fichas/{fichaId}/historico")
public class HistoricoFichaController {

    private final HistoricoFichaService servico;

    public HistoricoFichaController(HistoricoFichaService servico) {
        this.servico = servico;
    }

    @GetMapping
    public List<RegistroAlteracaoFichaResponse> listar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                                       @PathVariable UUID mesaId,
                                                       @PathVariable UUID fichaId,
                                                       @RequestParam(defaultValue = "100") int limite) {
        return servico.listar(mesaId, fichaId, principal.getId(), limite);
    }
}
