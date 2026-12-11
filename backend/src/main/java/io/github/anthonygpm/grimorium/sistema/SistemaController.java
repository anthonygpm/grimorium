package io.github.anthonygpm.grimorium.sistema;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;

/**
 * Leitura dos sistemas de RPG. O front usa a definição para montar a tela da ficha
 * (campos, grupos e rótulos) sem nada fixo no código.
 */
@RestController
@RequestMapping("/api/sistemas")
public class SistemaController {

    private final SistemaService servico;

    public SistemaController(SistemaService servico) {
        this.servico = servico;
    }

    public record SistemaResumo(String id, String nome, String versao) {
    }

    @GetMapping
    public List<SistemaResumo> listar() {
        return servico.listar().stream()
                .map(sistema -> new SistemaResumo(sistema.getSlug(), sistema.getNome(), sistema.getVersao()))
                .toList();
    }

    @GetMapping("/{slug}")
    public DefinicaoSistema definicao(@PathVariable String slug) {
        return servico.definicaoDe(slug)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Sistema não encontrado."));
    }
}
