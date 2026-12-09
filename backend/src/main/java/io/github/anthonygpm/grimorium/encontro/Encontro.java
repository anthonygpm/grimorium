package io.github.anthonygpm.grimorium.encontro;

import java.time.Instant;
import java.util.UUID;

import io.github.anthonygpm.grimorium.erro.RequisicaoInvalidaException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Encontro de combate ativo (ou encerrado) de uma mesa, controlando rodada e turno atual.
 */
@Entity
@Table(name = "encontros")
public class Encontro {

    @Id
    private UUID id;

    @Column(name = "mesa_id", nullable = false)
    private UUID mesaId;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(nullable = false)
    private int rodada;

    @Column(name = "indice_turno", nullable = false)
    private int indiceTurno;

    @Column(nullable = false)
    private boolean ativo;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "encerrado_em")
    private Instant encerradoEm;

    protected Encontro() {
    }

    public Encontro(UUID mesaId, String nome) {
        this.id = UUID.randomUUID();
        this.mesaId = mesaId;
        this.nome = nome;
        this.rodada = 1;
        this.indiceTurno = 0;
        this.ativo = true;
        this.criadoEm = Instant.now();
    }

    public void avancarTurno(int totalCombatentes) {
        if (totalCombatentes <= 0) {
            throw new RequisicaoInvalidaException(
                    "combatentes",
                    "Adicione ao menos um combatente antes de avançar o turno.");
        }
        if (indiceTurno + 1 >= totalCombatentes) {
            this.indiceTurno = 0;
            this.rodada++;
        } else {
            this.indiceTurno++;
        }
    }

    public void voltarTurno(int totalCombatentes) {
        if (totalCombatentes <= 0) {
            throw new RequisicaoInvalidaException(
                    "combatentes",
                    "Adicione ao menos um combatente antes de voltar o turno.");
        }
        if (indiceTurno > 0) {
            this.indiceTurno--;
        } else if (rodada > 1) {
            this.rodada--;
            this.indiceTurno = totalCombatentes - 1;
        } else {
            this.rodada = 1;
            this.indiceTurno = 0;
        }
    }

    public void ajustarIndiceAposRemocao(int indiceRemovido, int novoTotal) {
        if (novoTotal <= 0) {
            this.indiceTurno = 0;
        } else if (indiceRemovido < this.indiceTurno) {
            this.indiceTurno = Math.max(0, this.indiceTurno - 1);
        } else if (this.indiceTurno >= novoTotal) {
            this.indiceTurno = 0;
        }
    }

    public void definirIndiceTurno(int novoIndice) {
        this.indiceTurno = Math.max(0, novoIndice);
    }

    public void encerrar(Instant agora) {
        this.ativo = false;
        this.encerradoEm = agora;
    }

    public UUID getId() {
        return id;
    }

    public UUID getMesaId() {
        return mesaId;
    }

    public String getNome() {
        return nome;
    }

    public int getRodada() {
        return rodada;
    }

    public int getIndiceTurno() {
        return indiceTurno;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public Instant getEncerradoEm() {
        return encerradoEm;
    }
}
