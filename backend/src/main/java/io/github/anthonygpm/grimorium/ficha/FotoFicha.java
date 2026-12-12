package io.github.anthonygpm.grimorium.ficha;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Foto do personagem de uma ficha (PNG, JPEG ou WebP, já recortada pelo front). */
@Entity
@Table(name = "fotos_fichas")
public class FotoFicha {

    @Id
    @Column(name = "ficha_id")
    private UUID fichaId;

    @Column(nullable = false, length = 20)
    private String tipo;

    @Column(nullable = false)
    private byte[] conteudo;

    @Column(name = "atualizada_em", nullable = false)
    private Instant atualizadaEm;

    protected FotoFicha() {
    }

    public FotoFicha(UUID fichaId, String tipo, byte[] conteudo) {
        this.fichaId = fichaId;
        substituir(tipo, conteudo);
    }

    public void substituir(String tipo, byte[] conteudo) {
        this.tipo = tipo;
        this.conteudo = conteudo;
        this.atualizadaEm = Instant.now();
    }

    public UUID getFichaId() {
        return fichaId;
    }

    public String getTipo() {
        return tipo;
    }

    public byte[] getConteudo() {
        return conteudo;
    }

    public Instant getAtualizadaEm() {
        return atualizadaEm;
    }
}
