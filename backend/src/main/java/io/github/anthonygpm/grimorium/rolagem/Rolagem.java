package io.github.anthonygpm.grimorium.rolagem;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.ColumnTransformer;

import io.github.anthonygpm.grimorium.usuario.EstilosDeDado;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Registro persistido de uma rolagem de dados dentro de uma mesa. */
@Entity
@Table(name = "rolagens")
public class Rolagem {

    @Id
    private UUID id;

    @Column(name = "mesa_id", nullable = false)
    private UUID mesaId;

    @Column(name = "autor_id", nullable = false)
    private UUID autorId;

    @Column(name = "autor_nome", nullable = false, length = 40)
    private String autorNome;

    /** Estilo dos dados de quem rolou, no momento da rolagem. */
    @Column(name = "autor_estilo_dados", nullable = false, length = 24)
    private String autorEstiloDados = EstilosDeDado.PADRAO;

    @Column(name = "ficha_id")
    private UUID fichaId;

    @Column(name = "chave_campo", length = 64)
    private String chaveCampo;

    @Column(length = 80)
    private String rotulo;

    @Column(nullable = false, length = 64)
    private String expressao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ModoRolagem modo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private OrigemRolagem origem;

    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "dados_rolados", nullable = false, columnDefinition = "jsonb")
    private String dadosRolados;

    @Column(nullable = false)
    private int modificador;

    @Column(nullable = false)
    private int total;

    @Column(nullable = false)
    private boolean secreta;

    @Column(name = "momento_especial", nullable = false)
    private boolean momentoEspecial;

    /** SUCESSO ou FALHA, pelos críticos do sistema (só em testes); nulo = sem crítico. */
    @Column(name = "critico", length = 10)
    private String critico;

    /** Passos que o dado de pavor desceu neste teste (Controlar o Pavor). */
    @Column(name = "pavor_passos", nullable = false)
    private int pavorPassos;

    /** O dado de pavor virou dado bônus neste teste (Abraçar o Pavor). */
    @Column(name = "pavor_abracado", nullable = false)
    private boolean pavorAbracado;

    /** O dado de pavor saiu 1 e o efeito de medo terminou. */
    @Column(name = "pavor_vencido", nullable = false)
    private boolean pavorVencido;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    protected Rolagem() {
        // exigido pelo JPA
    }

    public Rolagem(UUID mesaId,
                   UUID autorId,
                   String autorNome,
                   UUID fichaId,
                   String chaveCampo,
                   String rotulo,
                   String expressao,
                   ModoRolagem modo,
                   OrigemRolagem origem,
                   String dadosRolados,
                   int modificador,
                   int total,
                   boolean secreta) {
        this(mesaId, autorId, autorNome, fichaId, chaveCampo, rotulo, expressao,
                modo, origem, dadosRolados, modificador, total, secreta, false);
    }

    public Rolagem(UUID mesaId,
                   UUID autorId,
                   String autorNome,
                   UUID fichaId,
                   String chaveCampo,
                   String rotulo,
                   String expressao,
                   ModoRolagem modo,
                   OrigemRolagem origem,
                   String dadosRolados,
                   int modificador,
                   int total,
                   boolean secreta,
                   boolean momentoEspecial) {
        this.id = UUID.randomUUID();
        this.mesaId = mesaId;
        this.autorId = autorId;
        this.autorNome = autorNome;
        this.fichaId = fichaId;
        this.chaveCampo = chaveCampo;
        this.rotulo = rotulo;
        this.expressao = expressao;
        this.modo = modo;
        this.origem = origem;
        this.dadosRolados = dadosRolados;
        this.modificador = modificador;
        this.total = total;
        this.secreta = secreta;
        this.momentoEspecial = momentoEspecial;
        this.criadoEm = Instant.now();
    }

    public void definirEstiloDoAutor(String estiloDados) {
        this.autorEstiloDados = estiloDados;
    }

    public void definirPavor(int passos, boolean abracado, boolean vencido) {
        this.pavorPassos = passos;
        this.pavorAbracado = abracado;
        this.pavorVencido = vencido;
    }

    public void definirCritico(String critico) {
        this.critico = critico;
    }

    public String getCritico() {
        return critico;
    }

    public int getPavorPassos() {
        return pavorPassos;
    }

    public boolean isPavorAbracado() {
        return pavorAbracado;
    }

    public boolean isPavorVencido() {
        return pavorVencido;
    }

    public String getAutorEstiloDados() {
        return autorEstiloDados;
    }

    public void atualizar(String rotulo, String dadosRolados, int total, boolean momentoEspecial) {
        this.rotulo = rotulo;
        this.dadosRolados = dadosRolados;
        this.total = total;
        this.momentoEspecial = momentoEspecial;
    }

    public UUID getId() {
        return id;
    }

    public UUID getMesaId() {
        return mesaId;
    }

    public UUID getAutorId() {
        return autorId;
    }

    public String getAutorNome() {
        return autorNome;
    }

    public UUID getFichaId() {
        return fichaId;
    }

    public String getChaveCampo() {
        return chaveCampo;
    }

    public String getRotulo() {
        return rotulo;
    }

    public String getExpressao() {
        return expressao;
    }

    public ModoRolagem getModo() {
        return modo;
    }

    public OrigemRolagem getOrigem() {
        return origem;
    }

    public String getDadosRolados() {
        return dadosRolados;
    }

    public int getModificador() {
        return modificador;
    }

    public int getTotal() {
        return total;
    }

    public boolean isSecreta() {
        return secreta;
    }

    public boolean isMomentoEspecial() {
        return momentoEspecial;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }
}
