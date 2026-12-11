package io.github.anthonygpm.grimorium.sistema;

/**
 * Sistema na lista da página "Sistemas" e na escolha do sistema ao criar mesa.
 *
 * @param embutido veio junto com o Grimorium (ex.: D&D 5e); ninguém altera pelo site
 * @param autorNome quem importou; nulo nos embutidos
 * @param meu foi o usuário que pediu a lista quem importou (só ele atualiza e arquiva)
 * @param arquivado não aparece ao criar mesa; as mesas que já usam continuam normais
 */
public record SistemaResumo(String id, String nome, String versao, String descricao,
                            boolean embutido, String autorNome, boolean meu, boolean arquivado) {
}
