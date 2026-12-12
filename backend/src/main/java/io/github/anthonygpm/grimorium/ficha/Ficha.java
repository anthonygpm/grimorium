package io.github.anthonygpm.grimorium.ficha;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.ColumnTransformer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Ficha de um personagem numa mesa. Guarda só o que o jogador escolhe (valores base);
 * os valores calculados vêm de {@link CalculadoraDeFicha}. Sem dono = NPC do mestre.
 */
@Entity
@Table(name = "fichas")
public class Ficha {

    @Id
    private UUID id;

    @Column(name = "mesa_id", nullable = false)
    private UUID mesaId;

    @Column(name = "dono_id")
    private UUID donoId;

    @Column(nullable = false, length = 80)
    private String nome;

    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "valores_base", nullable = false, columnDefinition = "jsonb")
    private String valoresBase;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    /** Milissegundos da última troca de foto; nulo = sem foto (mostra as letras). */
    @Column(name = "foto_versao")
    private Long fotoVersao;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    protected Ficha() {
        // exigido pelo JPA
    }

    public Ficha(UUID mesaId, UUID donoId, String nome, String valoresBaseJson) {
        this.id = UUID.randomUUID();
        this.mesaId = mesaId;
        this.donoId = donoId;
        this.nome = nome;
        this.valoresBase = valoresBaseJson;
        this.criadoEm = Instant.now();
        this.atualizadoEm = this.criadoEm;
    }

    public void atualizar(String nome, String valoresBaseJson) {
        this.nome = nome;
        this.valoresBase = valoresBaseJson;
        this.atualizadoEm = Instant.now();
    }

    public void definirFotoVersao(Long fotoVersao) {
        this.fotoVersao = fotoVersao;
    }

    public Long getFotoVersao() {
        return fotoVersao;
    }

    /** Novo dono (null = NPC do mestre). */
    public void transferir(UUID donoId) {
        this.donoId = donoId;
        this.atualizadoEm = Instant.now();
    }

    public boolean ehNpc() {
        return donoId == null;
    }

    public boolean pertenceA(UUID usuarioId) {
        return donoId != null && donoId.equals(usuarioId);
    }

    public UUID getId() {
        return id;
    }

    public UUID getMesaId() {
        return mesaId;
    }

    public UUID getDonoId() {
        return donoId;
    }

    public String getNome() {
        return nome;
    }

    public String getValoresBase() {
        return valoresBase;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public Instant getAtualizadoEm() {
        return atualizadoEm;
    }
}
