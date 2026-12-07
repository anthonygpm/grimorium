package io.github.anthonygpm.grimorium.mesa;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Link de convite de uma mesa. Apenas um pode ficar ativo por vez. */
@Entity
@Table(name = "convites")
public class Convite {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mesa_id", nullable = false)
    private Mesa mesa;

    @Column(nullable = false, unique = true, length = 64)
    private String token;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "revogado_em")
    private Instant revogadoEm;

    protected Convite() {
        // exigido pelo JPA
    }

    public Convite(Mesa mesa, String token) {
        this.id = UUID.randomUUID();
        this.mesa = mesa;
        this.token = token;
        this.criadoEm = Instant.now();
    }

    public void revogar() {
        this.revogadoEm = Instant.now();
    }

    public boolean estaAtivo() {
        return revogadoEm == null;
    }

    public UUID getId() {
        return id;
    }

    public Mesa getMesa() {
        return mesa;
    }

    public String getToken() {
        return token;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public Instant getRevogadoEm() {
        return revogadoEm;
    }
}
