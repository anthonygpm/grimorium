package io.github.anthonygpm.grimorium.encontro;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Participante de um encontro (ficha de jogador ou NPC controlado pelo mestre).
 */
@Entity
@Table(name = "combatentes")
public class Combatente {

    @Id
    private UUID id;

    @Column(name = "encontro_id", nullable = false)
    private UUID encontroId;

    @Column(name = "ficha_id")
    private UUID fichaId;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(nullable = false)
    private boolean npc;

    @Column(nullable = false)
    private int iniciativa;

    @Column(name = "bonus_iniciativa", nullable = false)
    private int bonusIniciativa;

    @Column(nullable = false)
    private int ordem;

    protected Combatente() {
    }

    public Combatente(UUID encontroId,
                      UUID fichaId,
                      String nome,
                      boolean npc,
                      int iniciativa,
                      int bonusIniciativa,
                      int ordem) {
        this.id = UUID.randomUUID();
        this.encontroId = encontroId;
        this.fichaId = fichaId;
        this.nome = nome;
        this.npc = npc;
        this.iniciativa = iniciativa;
        this.bonusIniciativa = bonusIniciativa;
        this.ordem = ordem;
    }

    public void definirOrdem(int ordem) {
        this.ordem = ordem;
    }

    public UUID getId() {
        return id;
    }

    public UUID getEncontroId() {
        return encontroId;
    }

    public UUID getFichaId() {
        return fichaId;
    }

    public String getNome() {
        return nome;
    }

    public boolean isNpc() {
        return npc;
    }

    public int getIniciativa() {
        return iniciativa;
    }

    public int getBonusIniciativa() {
        return bonusIniciativa;
    }

    public int getOrdem() {
        return ordem;
    }
}
