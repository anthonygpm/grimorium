package io.github.anthonygpm.grimorium.importacao;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;
import io.github.anthonygpm.grimorium.erro.RequisicaoInvalidaException;
import io.github.anthonygpm.grimorium.importacao.ImportacaoDeSistemasService.ResultadoAtualizacao;
import io.github.anthonygpm.grimorium.sistema.SistemaResumo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Importar, atualizar e arquivar sistemas. O corpo de importar e atualizar é a própria
 * definição em JSON (formato em docs/formato-sistema.md); erros voltam com o caminho de cada um.
 */
@RestController
@RequestMapping("/api/sistemas")
public class ImportacaoDeSistemasController {

    /** Uma definição grande de verdade (D&D 5e completo) tem uns 30 KB; 1 MB sobra. */
    static final int TAMANHO_MAXIMO = 1_000_000;

    private final ImportacaoDeSistemasService servico;

    public ImportacaoDeSistemasController(ImportacaoDeSistemasService servico) {
        this.servico = servico;
    }

    public record ArquivadoRequest(@NotNull Boolean arquivado) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SistemaResumo importar(@AuthenticationPrincipal UsuarioPrincipal principal, @RequestBody String json) {
        return servico.importar(limitar(json), principal.getId());
    }

    /**
     * @param confirmar repetir com {@code true} depois de ver as fichas afetadas (resposta 409)
     */
    @PutMapping("/{slug}")
    public ResultadoAtualizacao atualizar(@AuthenticationPrincipal UsuarioPrincipal principal,
                                          @PathVariable String slug,
                                          @RequestParam(defaultValue = "false") boolean confirmar,
                                          @RequestBody String json) {
        return servico.atualizar(slug, limitar(json), principal.getId(), confirmar);
    }

    @PutMapping("/{slug}/arquivado")
    public SistemaResumo definirArquivado(@AuthenticationPrincipal UsuarioPrincipal principal,
                                          @PathVariable String slug,
                                          @RequestBody @Valid ArquivadoRequest pedido) {
        return servico.definirArquivado(slug, pedido.arquivado(), principal.getId());
    }

    private static String limitar(String json) {
        if (json.length() > TAMANHO_MAXIMO) {
            throw new RequisicaoInvalidaException("definicao", "O arquivo é grande demais (máximo de 1 MB).");
        }
        return json;
    }
}
