package io.github.anthonygpm.grimorium.sistema;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;
import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;

/**
 * Leitura dos sistemas de RPG. O front usa a definição para montar a tela da ficha
 * (campos, grupos e rótulos) sem nada fixo no código. Importar, atualizar e arquivar
 * ficam em {@code importacao.ImportacaoDeSistemasController}.
 */
@RestController
@RequestMapping("/api/sistemas")
public class SistemaController {

    private final SistemaService servico;

    public SistemaController(SistemaService servico) {
        this.servico = servico;
    }

    /** Todos os sistemas, arquivados inclusive (o front esconde os arquivados ao criar mesa). */
    @GetMapping
    public List<SistemaResumo> listar(@AuthenticationPrincipal UsuarioPrincipal principal) {
        return servico.listarResumos(principal.getId());
    }

    @GetMapping("/{slug}")
    public DefinicaoSistema definicao(@PathVariable String slug) {
        return servico.definicaoDe(slug)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Sistema não encontrado."));
    }
}
