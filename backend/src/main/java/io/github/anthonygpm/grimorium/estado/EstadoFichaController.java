package io.github.anthonygpm.grimorium.estado;

import java.util.List;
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
import io.github.anthonygpm.grimorium.estado.EstadoFichaDtos.AlteracaoValorRequest;
import io.github.anthonygpm.grimorium.estado.EstadoFichaDtos.CriarEstadoFichaRequest;
import io.github.anthonygpm.grimorium.estado.EstadoFichaDtos.EstadoFichaResponse;
import io.github.anthonygpm.grimorium.estado.EstadoFichaDtos.PvTemporarioRequest;
import io.github.anthonygpm.grimorium.estado.EstadoFichaDtos.RecursoGastoRequest;
import io.github.anthonygpm.grimorium.ficha.FichaDtos.CriarFichaRequest;
import io.github.anthonygpm.grimorium.ficha.FichaService;
import jakarta.validation.Valid;

/**
 * Endpoints para acompanhar e alterar PV atual, PV temporário e recursos gastos em tempo real.
 */
@RestController
@RequestMapping("/api/mesas/{mesaId}/estados")
public class EstadoFichaController {

    private final EstadoFichaService servico;
    private final FichaService fichas;

    public EstadoFichaController(EstadoFichaService servico, FichaService fichas) {
        this.servico = servico;
        this.fichas = fichas;
    }

    @GetMapping
    public List<EstadoFichaResponse> listar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                            @PathVariable UUID mesaId) {
        return servico.listar(mesaId, principal.getId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EstadoFichaResponse criar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                     @PathVariable UUID mesaId,
                                     @Valid @RequestBody CriarEstadoFichaRequest pedido) {
        // Cria uma ficha de verdade (com valores padrão); o estado nasce junto com ela.
        var ficha = fichas.criar(mesaId, principal.getId(),
                new CriarFichaRequest(pedido.nomePersonagem(), pedido.donoId(), null, null));
        return servico.buscar(mesaId, ficha.id(), principal.getId());
    }

    @PostMapping("/{fichaId}/dano")
    public EstadoFichaResponse aplicarDano(@AuthenticationPrincipal UsuarioPrincipal principal,
                                           @PathVariable UUID mesaId,
                                           @PathVariable UUID fichaId,
                                           @Valid @RequestBody AlteracaoValorRequest pedido) {
        return servico.aplicarDano(mesaId, fichaId, principal.getId(), pedido.valor());
    }

    @PostMapping("/{fichaId}/cura")
    public EstadoFichaResponse aplicarCura(@AuthenticationPrincipal UsuarioPrincipal principal,
                                           @PathVariable UUID mesaId,
                                           @PathVariable UUID fichaId,
                                           @Valid @RequestBody AlteracaoValorRequest pedido) {
        return servico.aplicarCura(mesaId, fichaId, principal.getId(), pedido.valor());
    }

    @PutMapping("/{fichaId}/pv-temporario")
    public EstadoFichaResponse definirPvTemporario(@AuthenticationPrincipal UsuarioPrincipal principal,
                                                   @PathVariable UUID mesaId,
                                                   @PathVariable UUID fichaId,
                                                   @Valid @RequestBody PvTemporarioRequest pedido) {
        return servico.definirPvTemporario(mesaId, fichaId, principal.getId(), pedido.valor());
    }

    /** Recebe o dado de pavor; se já tinha, o dado sobe um passo. */
    @PostMapping("/{fichaId}/pavor")
    public EstadoFichaResponse aplicarPavor(@AuthenticationPrincipal UsuarioPrincipal principal,
                                            @PathVariable UUID mesaId,
                                            @PathVariable UUID fichaId) {
        return servico.aplicarPavor(mesaId, fichaId, principal.getId());
    }

    @DeleteMapping("/{fichaId}/pavor")
    public EstadoFichaResponse removerPavor(@AuthenticationPrincipal UsuarioPrincipal principal,
                                            @PathVariable UUID mesaId,
                                            @PathVariable UUID fichaId) {
        return servico.removerPavor(mesaId, fichaId, principal.getId());
    }

    @PutMapping("/{fichaId}/recursos/{chave}")
    public EstadoFichaResponse alterarRecurso(@AuthenticationPrincipal UsuarioPrincipal principal,
                                              @PathVariable UUID mesaId,
                                              @PathVariable UUID fichaId,
                                              @PathVariable String chave,
                                              @Valid @RequestBody RecursoGastoRequest pedido) {
        return servico.alterarRecurso(mesaId, fichaId, principal.getId(), chave, pedido.gasto());
    }
}
