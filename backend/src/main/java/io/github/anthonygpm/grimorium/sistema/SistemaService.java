package io.github.anthonygpm.grimorium.sistema;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.erro.ConflitoException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Salva e carrega sistemas. Os endpoints de importação chegam na issue #8;
 * aqui fica só a regra, já testada.
 */
@Service
public class SistemaService {

    private final SistemaRepository sistemas;
    private final LeitorDeDefinicao leitor;
    private final JsonMapper jsonMapper;

    public SistemaService(SistemaRepository sistemas, LeitorDeDefinicao leitor, JsonMapper jsonMapper) {
        this.sistemas = sistemas;
        this.leitor = leitor;
        this.jsonMapper = jsonMapper;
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
    public Optional<DefinicaoSistema> definicaoDe(String slug) {
        return sistemas.findBySlug(slug)
                .map(sistema -> jsonMapper.readValue(sistema.getDefinicao(), DefinicaoSistema.class));
    }
}
