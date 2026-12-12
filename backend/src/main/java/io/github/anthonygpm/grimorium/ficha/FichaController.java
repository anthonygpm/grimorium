package io.github.anthonygpm.grimorium.ficha;

import java.util.List;
import java.util.Map;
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
import io.github.anthonygpm.grimorium.ficha.FichaDtos.AtualizarFichaRequest;
import io.github.anthonygpm.grimorium.ficha.FichaDtos.CriarFichaRequest;
import io.github.anthonygpm.grimorium.ficha.FichaDtos.FichaResponse;
import io.github.anthonygpm.grimorium.ficha.FichaDtos.PreVisualizarRequest;
import io.github.anthonygpm.grimorium.ficha.FichaDtos.TrocarDonoRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/mesas/{mesaId}/fichas")
public class FichaController {

    private final FichaService servico;

    public FichaController(FichaService servico) {
        this.servico = servico;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FichaResponse criar(@AuthenticationPrincipal UsuarioPrincipal principal, @PathVariable UUID mesaId,
                               @Valid @RequestBody CriarFichaRequest pedido) {
        return servico.criar(mesaId, principal.getId(), pedido);
    }

    @PostMapping("/pre-visualizar")
    public Map<String, Integer> preVisualizar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                              @PathVariable UUID mesaId, @RequestBody PreVisualizarRequest pedido) {
        return servico.preVisualizar(mesaId, principal.getId(), pedido.valoresBase());
    }

    @GetMapping
    public List<FichaResponse> listar(@AuthenticationPrincipal UsuarioPrincipal principal, @PathVariable UUID mesaId) {
        return servico.listar(mesaId, principal.getId());
    }

    @GetMapping("/{fichaId}")
    public FichaResponse ver(@AuthenticationPrincipal UsuarioPrincipal principal, @PathVariable UUID mesaId,
                             @PathVariable UUID fichaId) {
        return servico.ver(mesaId, fichaId, principal.getId());
    }

    @PutMapping("/{fichaId}")
    public FichaResponse atualizar(@AuthenticationPrincipal UsuarioPrincipal principal, @PathVariable UUID mesaId,
                                   @PathVariable UUID fichaId, @Valid @RequestBody AtualizarFichaRequest pedido) {
        return servico.atualizar(mesaId, fichaId, principal.getId(), pedido);
    }

    /** Exclui a ficha: o mestre, qualquer uma; o jogador, só a própria. */
    @DeleteMapping("/{fichaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@AuthenticationPrincipal UsuarioPrincipal principal, @PathVariable UUID mesaId,
                        @PathVariable UUID fichaId) {
        servico.excluir(mesaId, fichaId, principal.getId());
    }

    /** Só o mestre: passa a ficha para outro participante, ou torna NPC com {@code donoId} nulo. */
    @PutMapping("/{fichaId}/dono")
    public FichaResponse trocarDono(@AuthenticationPrincipal UsuarioPrincipal principal, @PathVariable UUID mesaId,
                                    @PathVariable UUID fichaId, @RequestBody TrocarDonoRequest pedido) {
        return servico.trocarDono(mesaId, fichaId, principal.getId(), pedido.donoId());
    }
}
