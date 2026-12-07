package io.github.anthonygpm.grimorium.mesa;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "mesas")
public class Mesa {

    @Id
    private UUID id;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(name = "sistema_slug", nullable = false, length = 40)
    private String sistemaSlug;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    protected Mesa() {
        // exigido pelo JPA
    }

    public Mesa(String nome, String sistemaSlug) {
        this.id = UUID.randomUUID();
        this.nome = nome;
        this.sistemaSlug = sistemaSlug;
        this.criadoEm = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public String getSistemaSlug() {
        return sistemaSlug;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }
}
