package io.github.anthonygpm.grimorium.ficha;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

    /** Foto do personagem: o corpo é a própria imagem (PNG, JPEG ou WebP, até 512 KB). */
    @PutMapping(value = "/{fichaId}/foto", consumes = {"image/png", "image/jpeg", "image/webp"})
    public FichaResponse definirFoto(@AuthenticationPrincipal UsuarioPrincipal principal, @PathVariable UUID mesaId,
                                     @PathVariable UUID fichaId, @RequestBody byte[] imagem) {
        return servico.definirFoto(mesaId, fichaId, principal.getId(), imagem);
    }

    @DeleteMapping("/{fichaId}/foto")
    public FichaResponse removerFoto(@AuthenticationPrincipal UsuarioPrincipal principal, @PathVariable UUID mesaId,
                                     @PathVariable UUID fichaId) {
        return servico.removerFoto(mesaId, fichaId, principal.getId());
    }

    /** A URL leva {@code ?v=fotoVersao}: cada troca muda a URL, então o navegador pode guardar a imagem. */
    @GetMapping("/{fichaId}/foto")
    public ResponseEntity<byte[]> foto(@AuthenticationPrincipal UsuarioPrincipal principal, @PathVariable UUID mesaId,
                                       @PathVariable UUID fichaId) {
        FotoFicha foto = servico.foto(mesaId, fichaId, principal.getId());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(foto.getTipo()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(foto.getConteudo());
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
