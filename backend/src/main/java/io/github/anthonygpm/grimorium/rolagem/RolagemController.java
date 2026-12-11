package io.github.anthonygpm.grimorium.rolagem;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;
import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.AtualizarRolagemRequest;
import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.RegistrarRolagemTtsRequest;
import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.RolagemResponse;
import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.RolarCampoRequest;
import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.RolarExpressaoRequest;
import jakarta.validation.Valid;

/** Endpoints de rolagem de dados no servidor e histórico em tempo real da mesa. */
@RestController
@RequestMapping("/api/mesas/{mesaId}/rolagens")
public class RolagemController {

    private final RolagemService servico;

    public RolagemController(RolagemService servico) {
        this.servico = servico;
    }

    @GetMapping
    public List<RolagemResponse> listar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                        @PathVariable UUID mesaId,
                                        @RequestParam(defaultValue = "50") int limite) {
        return servico.listar(mesaId, principal.getId(), limite);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RolagemResponse rolarExpressao(@AuthenticationPrincipal UsuarioPrincipal principal,
                                          @PathVariable UUID mesaId,
                                          @Valid @RequestBody RolarExpressaoRequest pedido) {
        return servico.rolarExpressao(mesaId, principal, pedido);
    }

    @PostMapping("/campo")
    @ResponseStatus(HttpStatus.CREATED)
    public RolagemResponse rolarCampo(@AuthenticationPrincipal UsuarioPrincipal principal,
                                      @PathVariable UUID mesaId,
                                      @Valid @RequestBody RolarCampoRequest pedido) {
        return servico.rolarCampo(mesaId, principal, pedido);
    }

    @PostMapping("/tts")
    @ResponseStatus(HttpStatus.CREATED)
    public RolagemResponse registrarTts(@AuthenticationPrincipal UsuarioPrincipal principal,
                                        @PathVariable UUID mesaId,
                                        @Valid @RequestBody RegistrarRolagemTtsRequest pedido) {
        return servico.registrarTts(mesaId, principal, pedido);
    }

    @PutMapping("/{rolagemId}")
    public RolagemResponse atualizar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                     @PathVariable UUID mesaId,
                                     @PathVariable UUID rolagemId,
                                     @Valid @RequestBody AtualizarRolagemRequest pedido) {
        return servico.atualizar(mesaId, rolagemId, principal.getId(), pedido);
    }

    @DeleteMapping("/{rolagemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@AuthenticationPrincipal UsuarioPrincipal principal,
                        @PathVariable UUID mesaId,
                        @PathVariable UUID rolagemId) {
        servico.remover(mesaId, rolagemId, principal.getId());
    }
}
