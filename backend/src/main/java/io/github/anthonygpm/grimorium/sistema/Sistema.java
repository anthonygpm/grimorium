package io.github.anthonygpm.grimorium.sistema;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.ColumnTransformer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Sistema de RPG salvo. A definição fica como JSON (coluna JSONB) exatamente como
 * foi validada; nome, slug e versão são copiados para colunas próprias para busca.
 */
@Entity
@Table(name = "sistemas")
public class Sistema {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 40)
    private String slug;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(nullable = false, length = 20)
    private String versao;

    // Guardado como texto no Java e convertido para JSONB pelo próprio PostgreSQL.
    @ColumnTransformer(write = "?::jsonb")
    @Column(nullable = false, columnDefinition = "jsonb")
    private String definicao;

    @Column(name = "autor_id")
    private UUID autorId;

    @Column(nullable = false)
    private boolean arquivado;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    protected Sistema() {
        // exigido pelo JPA
    }

    public Sistema(DefinicaoSistema definicao, String definicaoJson, UUID autorId) {
        this.id = UUID.randomUUID();
        this.autorId = autorId;
        this.criadoEm = Instant.now();
        atualizar(definicao, definicaoJson);
    }

    public void atualizar(DefinicaoSistema definicao, String definicaoJson) {
        this.slug = definicao.id();
        this.nome = definicao.nome();
        this.versao = definicao.versao();
        this.definicao = definicaoJson;
        this.atualizadoEm = Instant.now();
    }

    /** Some da lista ao criar mesa; as mesas que já usam o sistema continuam normais. */
    public void definirArquivado(boolean arquivado) {
        this.arquivado = arquivado;
        this.atualizadoEm = Instant.now();
    }

    /** Veio junto com a aplicação (ex.: D&D 5e): ninguém altera pelo site. */
    public boolean ehEmbutido() {
        return autorId == null;
    }

    public boolean importadoPor(UUID usuarioId) {
        return autorId != null && autorId.equals(usuarioId);
    }

    public boolean isArquivado() {
        return arquivado;
    }

    public UUID getId() {
        return id;
    }

    public String getSlug() {
        return slug;
    }

    public String getNome() {
        return nome;
    }

    public String getVersao() {
        return versao;
    }

    public String getDefinicao() {
        return definicao;
    }

    public UUID getAutorId() {
        return autorId;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public Instant getAtualizadoEm() {
        return atualizadoEm;
    }
}
