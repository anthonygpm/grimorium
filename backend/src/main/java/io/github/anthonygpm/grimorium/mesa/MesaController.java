package io.github.anthonygpm.grimorium.mesa;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.CriarMesaRequest;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.MesaDetalheResponse;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.MesaResumoResponse;
import jakarta.validation.Valid;

/**
 * Criação, listagem, visualização e exclusão das mesas de RPG do usuário logado.
 */
@RestController
@RequestMapping("/api/mesas")
public class MesaController {

    private final MesaService mesaService;

    public MesaController(MesaService mesaService) {
        this.mesaService = mesaService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MesaDetalheResponse criar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                     @Valid @RequestBody CriarMesaRequest pedido) {
        return mesaService.criar(principal.getId(), pedido);
    }

    @GetMapping
    public List<MesaResumoResponse> listar(@AuthenticationPrincipal UsuarioPrincipal principal) {
        return mesaService.listarDoUsuario(principal.getId());
    }

    @GetMapping("/{id}")
    public MesaDetalheResponse ver(@AuthenticationPrincipal UsuarioPrincipal principal,
                                   @PathVariable UUID id) {
        return mesaService.ver(id, principal.getId());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@AuthenticationPrincipal UsuarioPrincipal principal, @PathVariable UUID id) {
        mesaService.excluir(id, principal.getId());
    }

    @DeleteMapping("/{id}/participantes/{usuarioId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removerParticipante(@AuthenticationPrincipal UsuarioPrincipal principal,
                                    @PathVariable UUID id,
                                    @PathVariable UUID usuarioId) {
        mesaService.removerParticipante(id, principal.getId(), usuarioId);
    }
}
