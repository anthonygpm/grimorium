package io.github.anthonygpm.grimorium.sistema;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.erro.ConflitoException;
import io.github.anthonygpm.grimorium.usuario.Usuario;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * Salva e carrega sistemas. A importação pelo site (com o efeito nas fichas) fica em
 * {@code importacao.ImportacaoDeSistemasService}; aqui fica o que não depende de mesas e fichas.
 */
@Service
public class SistemaService {

    private final SistemaRepository sistemas;
    private final LeitorDeDefinicao leitor;
    private final JsonMapper jsonMapper;
    private final UsuarioRepository usuarios;

    public SistemaService(SistemaRepository sistemas, LeitorDeDefinicao leitor, JsonMapper jsonMapper,
                          UsuarioRepository usuarios) {
        this.sistemas = sistemas;
        this.leitor = leitor;
        this.jsonMapper = jsonMapper;
        this.usuarios = usuarios;
    }

    /**
     * Valida e salva um sistema novo.
     *
     * @param autorId quem importou; nulo para sistemas embutidos
     * @throws DefinicaoInvalidaException se a definição tiver problemas
     * @throws ConflitoException se já existir um sistema com o mesmo id
     */
    @Transactional
    public Sistema criar(String json, UUID autorId) {
        DefinicaoSistema definicao = leitor.ler(json);
        if (sistemas.existsBySlug(definicao.id())) {
            throw new ConflitoException("Já existe um sistema com o id \"" + definicao.id() + "\".");
        }
        // Salva a versão normalizada (sem espaços nem campos extras), não o texto original.
        return sistemas.save(new Sistema(definicao, jsonMapper.writeValueAsString(definicao), autorId));
    }

    /**
     * Cria ou atualiza um sistema que vem junto com a aplicação (ex.: D&D 5e).
     * Só sobrescreve sistemas embutidos (sem autor) e só quando a versão mudou;
     * um sistema importado por um mestre com o mesmo id nunca é tocado.
     *
     * @return o que aconteceu, para registro no log
     */
    @Transactional
    public ResultadoSincronizacao sincronizarEmbutido(String json) {
        DefinicaoSistema definicao = leitor.ler(json);
        String normalizado = jsonMapper.writeValueAsString(definicao);
        return sistemas.findBySlug(definicao.id())
                .map(existente -> {
                    if (existente.getAutorId() != null) {
                        return ResultadoSincronizacao.IGNORADO_PERTENCE_A_UM_MESTRE;
                    }
                    if (existente.getVersao().equals(definicao.versao())) {
                        return ResultadoSincronizacao.JA_ATUALIZADO;
                    }
                    existente.atualizar(definicao, normalizado);
                    return ResultadoSincronizacao.ATUALIZADO;
                })
                .orElseGet(() -> {
                    sistemas.save(new Sistema(definicao, normalizado, null));
                    return ResultadoSincronizacao.CRIADO;
                });
    }

    public enum ResultadoSincronizacao { CRIADO, ATUALIZADO, JA_ATUALIZADO, IGNORADO_PERTENCE_A_UM_MESTRE }

    @Transactional(readOnly = true)
    public List<Sistema> listar() {
        return sistemas.findAll(Sort.by("nome"));
    }

    @Transactional(readOnly = true)
    public boolean existe(String slug) {
        return sistemas.existsBySlug(slug);
    }

    @Transactional(readOnly = true)
    public Optional<Sistema> buscar(String slug) {
        return sistemas.findBySlug(slug);
    }

    /** Todos os sistemas, arquivados inclusive, como o usuário vê na lista. */
    @Transactional(readOnly = true)
    public List<SistemaResumo> listarResumos(UUID usuarioId) {
        List<Sistema> todos = listar();
        Set<UUID> autores = todos.stream().map(Sistema::getAutorId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> nomes = usuarios.findAllById(autores).stream()
                .collect(Collectors.toMap(Usuario::getId, Usuario::getNomeExibicao));
        return todos.stream().map(sistema -> resumir(sistema, usuarioId, nomes.get(sistema.getAutorId()))).toList();
    }

    @Transactional(readOnly = true)
    public SistemaResumo resumir(Sistema sistema, UUID usuarioId) {
        String autorNome = sistema.ehEmbutido() ? null
                : usuarios.findById(sistema.getAutorId()).map(Usuario::getNomeExibicao).orElse(null);
        return resumir(sistema, usuarioId, autorNome);
    }

    private SistemaResumo resumir(Sistema sistema, UUID usuarioId, String autorNome) {
        String descricao = jsonMapper.readValue(sistema.getDefinicao(), DefinicaoSistema.class).descricao();
        return new SistemaResumo(sistema.getSlug(), sistema.getNome(), sistema.getVersao(), descricao,
                sistema.ehEmbutido(), autorNome, sistema.importadoPor(usuarioId), sistema.isArquivado());
    }

    @Transactional(readOnly = true)
    public Optional<DefinicaoSistema> definicaoDe(String slug) {
        return sistemas.findBySlug(slug)
                .map(sistema -> jsonMapper.readValue(sistema.getDefinicao(), DefinicaoSistema.class));
    }
}
