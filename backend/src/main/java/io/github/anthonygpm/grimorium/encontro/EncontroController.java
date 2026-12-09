package io.github.anthonygpm.grimorium.encontro;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;
import io.github.anthonygpm.grimorium.encontro.EncontroDtos.AdicionarCombatenteRequest;
import io.github.anthonygpm.grimorium.encontro.EncontroDtos.EncontroEstadoResponse;
import io.github.anthonygpm.grimorium.encontro.EncontroDtos.IniciarEncontroRequest;
import io.github.anthonygpm.grimorium.encontro.EncontroDtos.ReordenarCombatentesRequest;
import jakarta.validation.Valid;

/**
 * Endpoints de controle de encontro, iniciativa e turno atual (restritos ao mestre para escrita).
 */
@RestController
@RequestMapping("/api/mesas/{mesaId}/encontro")
public class EncontroController {

    private final EncontroService servico;

    public EncontroController(EncontroService servico) {
        this.servico = servico;
    }

    @GetMapping
    public EncontroEstadoResponse consultar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                            @PathVariable UUID mesaId) {
        return servico.consultar(mesaId, principal.getId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EncontroEstadoResponse iniciar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                          @PathVariable UUID mesaId,
                                          @RequestBody(required = false) @Valid IniciarEncontroRequest pedido) {
        return servico.iniciar(mesaId, principal.getId(), pedido);
    }

    @PostMapping("/combatentes")
    @ResponseStatus(HttpStatus.CREATED)
    public EncontroEstadoResponse adicionarCombatente(@AuthenticationPrincipal UsuarioPrincipal principal,
                                                      @PathVariable UUID mesaId,
                                                      @Valid @RequestBody AdicionarCombatenteRequest pedido) {
        return servico.adicionarCombatente(mesaId, principal.getId(), pedido);
    }

    @DeleteMapping("/combatentes/{combatenteId}")
    public EncontroEstadoResponse removerCombatente(@AuthenticationPrincipal UsuarioPrincipal principal,
                                                    @PathVariable UUID mesaId,
                                                    @PathVariable UUID combatenteId) {
        return servico.removerCombatente(mesaId, combatenteId, principal.getId());
    }

    @PutMapping("/ordem")
    public EncontroEstadoResponse reordenar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                            @PathVariable UUID mesaId,
                                            @Valid @RequestBody ReordenarCombatentesRequest pedido) {
        return servico.reordenar(mesaId, principal.getId(), pedido);
    }

    @PostMapping("/ordenar-por-iniciativa")
    public EncontroEstadoResponse ordenarPorIniciativa(@AuthenticationPrincipal UsuarioPrincipal principal,
                                                       @PathVariable UUID mesaId) {
        return servico.ordenarPorIniciativa(mesaId, principal.getId());
    }

    @PostMapping("/proximo-turno")
    public EncontroEstadoResponse avancarTurno(@AuthenticationPrincipal UsuarioPrincipal principal,
                                               @PathVariable UUID mesaId) {
        return servico.avancarTurno(mesaId, principal.getId());
    }

    @PostMapping("/turno-anterior")
    public EncontroEstadoResponse voltarTurno(@AuthenticationPrincipal UsuarioPrincipal principal,
                                              @PathVariable UUID mesaId) {
        return servico.voltarTurno(mesaId, principal.getId());
    }

    @DeleteMapping
    public EncontroEstadoResponse encerrar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                           @PathVariable UUID mesaId) {
        return servico.encerrar(mesaId, principal.getId());
    }
}
