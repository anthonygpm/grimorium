package io.github.anthonygpm.grimorium.usuario;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    private UUID id;

    @Column(name = "nome_exibicao", nullable = false, length = 40)
    private String nomeExibicao;

    @Column(unique = true)
    private String email;

    @Column(name = "senha_hash")
    private String senhaHash;

    @Column(name = "discord_id", unique = true, length = 32)
    private String discordId;

    @Column(name = "estilo_dados", nullable = false, length = 24)
    private String estiloDados = EstilosDeDado.PADRAO;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    protected Usuario() {
        // exigido pelo JPA
    }

    private Usuario(String nomeExibicao) {
        this.id = UUID.randomUUID();
        this.nomeExibicao = nomeExibicao;
        this.criadoEm = Instant.now();
    }

    public static Usuario comSenha(String nomeExibicao, String email, String senhaHash) {
        var usuario = new Usuario(nomeExibicao);
        usuario.email = email;
        usuario.senhaHash = senhaHash;
        return usuario;
    }

    public static Usuario comDiscord(String nomeExibicao, String discordId, String email) {
        var usuario = new Usuario(nomeExibicao);
        usuario.discordId = discordId;
        usuario.email = email;
        return usuario;
    }

    /** Um dos {@link EstilosDeDado#TODOS}; quem chama valida. */
    public void definirEstiloDados(String estiloDados) {
        this.estiloDados = estiloDados;
    }

    public String getEstiloDados() {
        return estiloDados;
    }

    public void vincularDiscord(String discordId) {
        this.discordId = discordId;
    }

    public UUID getId() {
        return id;
    }

    public String getNomeExibicao() {
        return nomeExibicao;
    }

    public String getEmail() {
        return email;
    }

    public String getSenhaHash() {
        return senhaHash;
    }

    public String getDiscordId() {
        return discordId;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }
}
