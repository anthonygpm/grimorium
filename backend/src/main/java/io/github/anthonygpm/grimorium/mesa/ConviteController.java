package io.github.anthonygpm.grimorium.mesa;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.ConvitePublicoResponse;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.ConviteResponse;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.MesaDetalheResponse;

/**
 * Endpoints de geração/revogação de convites pelo mestre e entrada por link.
 */
@RestController
public class ConviteController {

    private final ConviteService conviteService;

    public ConviteController(ConviteService conviteService) {
        this.conviteService = conviteService;
    }

    @GetMapping("/api/mesas/{mesaId}/convite")
    public ConviteResponse obter(@AuthenticationPrincipal UsuarioPrincipal principal,
                                 @PathVariable UUID mesaId) {
        return conviteService.obterAtivo(mesaId, principal.getId());
    }

    @PostMapping("/api/mesas/{mesaId}/convite")
    @ResponseStatus(HttpStatus.CREATED)
    public ConviteResponse gerar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                 @PathVariable UUID mesaId) {
        return conviteService.gerar(mesaId, principal.getId());
    }

    @DeleteMapping("/api/mesas/{mesaId}/convite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revogar(@AuthenticationPrincipal UsuarioPrincipal principal,
                        @PathVariable UUID mesaId) {
        conviteService.revogar(mesaId, principal.getId());
    }

    @GetMapping("/api/convites/{token}")
    public ConvitePublicoResponse verPublico(@PathVariable String token) {
        return conviteService.verPublico(token);
    }

    @PostMapping("/api/convites/{token}/entrar")
    public MesaDetalheResponse entrar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                      @PathVariable String token) {
        return conviteService.entrar(token, principal.getId());
    }
}
