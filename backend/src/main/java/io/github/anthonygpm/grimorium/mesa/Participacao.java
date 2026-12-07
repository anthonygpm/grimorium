package io.github.anthonygpm.grimorium.mesa;

import java.time.Instant;
import java.util.UUID;

import io.github.anthonygpm.grimorium.usuario.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Vínculo de um usuário com uma mesa (como MESTRE ou JOGADOR). */
@Entity
@Table(name = "participacoes")
public class Participacao {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mesa_id", nullable = false)
    private Mesa mesa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Papel papel;

    @Column(name = "entrou_em", nullable = false)
    private Instant entrouEm;

    protected Participacao() {
        // exigido pelo JPA
    }

    public Participacao(Mesa mesa, Usuario usuario, Papel papel) {
        this.id = UUID.randomUUID();
        this.mesa = mesa;
        this.usuario = usuario;
        this.papel = papel;
        this.entrouEm = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public Mesa getMesa() {
        return mesa;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public Papel getPapel() {
        return papel;
    }

    public Instant getEntrouEm() {
        return entrouEm;
    }
}
