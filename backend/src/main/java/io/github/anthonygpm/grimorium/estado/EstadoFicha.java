package io.github.anthonygpm.grimorium.estado;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.ColumnTransformer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Estado mutável de sessão de uma ficha (PV atual, PV temporário e recursos gastos).
 * Separado dos dados estruturais da ficha, cujos máximos vêm de {@code FichaCalculada}.
 */
@Entity
@Table(name = "estado_ficha")
public class EstadoFicha {

    @Id
    @Column(name = "ficha_id")
    private UUID fichaId;

    @Column(name = "mesa_id", nullable = false)
    private UUID mesaId;

    @Column(name = "dono_id")
    private UUID donoId;

    @Column(name = "nome_personagem", nullable = false, length = 80)
    private String nomePersonagem;

    @Column(name = "pv_atual", nullable = false)
    private int pvAtual;

    @Column(name = "pv_temporario", nullable = false)
    private int pvTemporario;

    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "recursos_gastos", nullable = false, columnDefinition = "jsonb")
    private String recursosGastos;

    /** Milissegundos da última troca de foto; nulo = sem foto (mostra as letras). */
    @Column(name = "foto_versao")
    private Long fotoVersao;

    /** Faces do dado de pavor que rola junto nos testes; nulo = sem pavor. */
    @Column(name = "dado_de_pavor")
    private Integer dadoDePavor;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    protected EstadoFicha() {
        // exigido pelo JPA
    }

    public EstadoFicha(UUID fichaId, UUID mesaId, UUID donoId, String nomePersonagem, int pvInicial) {
        this.fichaId = fichaId;
        this.mesaId = mesaId;
        this.donoId = donoId;
        this.nomePersonagem = nomePersonagem;
        this.pvAtual = Math.max(0, pvInicial);
        this.pvTemporario = 0;
        this.recursosGastos = "{}";
        this.atualizadoEm = Instant.now();
    }

    public Integer getDadoDePavor() {
        return dadoDePavor;
    }

    public void definirDadoDePavor(Integer faces) {
        this.dadoDePavor = faces;
        this.atualizadoEm = Instant.now();
    }

    public void definirFotoVersao(Long fotoVersao) {
        this.fotoVersao = fotoVersao;
    }

    public Long getFotoVersao() {
        return fotoVersao;
    }

    /** Acompanha a troca de dono da ficha (null = NPC). */
    public void transferir(UUID donoId) {
        this.donoId = donoId;
        this.atualizadoEm = Instant.now();
    }

    public void renomear(String nomePersonagem) {
        this.nomePersonagem = nomePersonagem;
        this.atualizadoEm = Instant.now();
    }

    public void aplicarDano(int dano) {
        int absorvido = Math.min(this.pvTemporario, dano);
        this.pvTemporario -= absorvido;
        int restante = dano - absorvido;
        this.pvAtual = Math.max(0, this.pvAtual - restante);
        this.atualizadoEm = Instant.now();
    }

    public void aplicarCura(int cura, int pvMax) {
        this.pvAtual = (int) Math.min(pvMax, (long) this.pvAtual + cura);
        this.atualizadoEm = Instant.now();
    }

    public void definirPvTemporario(int valor) {
        this.pvTemporario = valor;
        this.atualizadoEm = Instant.now();
    }

    public void atualizarRecursosGastos(String json) {
        this.recursosGastos = json;
        this.atualizadoEm = Instant.now();
    }

    public boolean pertenceA(UUID usuarioId) {
        return donoId != null && donoId.equals(usuarioId);
    }

    public UUID getFichaId() {
        return fichaId;
    }

    public UUID getMesaId() {
        return mesaId;
    }

    public UUID getDonoId() {
        return donoId;
    }

    public String getNomePersonagem() {
        return nomePersonagem;
    }

    public int getPvAtual() {
        return pvAtual;
    }

    public int getPvTemporario() {
        return pvTemporario;
    }

    public String getRecursosGastos() {
        return recursosGastos;
    }

    public Instant getAtualizadoEm() {
        return atualizadoEm;
    }
}
