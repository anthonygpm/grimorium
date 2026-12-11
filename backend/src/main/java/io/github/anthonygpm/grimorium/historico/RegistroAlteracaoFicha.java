package io.github.anthonygpm.grimorium.historico;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Registro imutável de alteração de estado, valor base ou metadado de uma ficha. */
@Entity
@Table(name = "historico_fichas")
public class RegistroAlteracaoFicha {

    @Id
    private UUID id;

    @Column(name = "mesa_id", nullable = false)
    private UUID mesaId;

    @Column(name = "ficha_id", nullable = false)
    private UUID fichaId;

    @Column(name = "autor_id", nullable = false)
    private UUID autorId;

    @Column(name = "autor_nome", nullable = false, length = 40)
    private String autorNome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TipoAlteracaoFicha tipo;

    @Column(nullable = false, length = 64)
    private String campo;

    @Column(name = "valor_anterior", length = 120)
    private String valorAnterior;

    @Column(name = "valor_novo", length = 120)
    private String valorNovo;

    @Column(length = 200)
    private String detalhe;

    @Column(name = "ocorrido_em", nullable = false)
    private Instant ocorridoEm;

    protected RegistroAlteracaoFicha() {
        // exigido pelo JPA
    }

    public RegistroAlteracaoFicha(UUID mesaId,
                                  UUID fichaId,
                                  UUID autorId,
                                  String autorNome,
                                  TipoAlteracaoFicha tipo,
                                  String campo,
                                  String valorAnterior,
                                  String valorNovo,
                                  String detalhe) {
        this.id = UUID.randomUUID();
        this.mesaId = mesaId;
        this.fichaId = fichaId;
        this.autorId = autorId;
        this.autorNome = limitar(autorNome, 40);
        this.tipo = tipo;
        this.campo = limitar(campo, 64);
        this.valorAnterior = limitar(valorAnterior, 120);
        this.valorNovo = limitar(valorNovo, 120);
        this.detalhe = limitar(detalhe, 200);
        this.ocorridoEm = Instant.now();
    }

    private static String limitar(String texto, int max) {
        if (texto == null || texto.length() <= max) {
            return texto;
        }
        return texto.substring(0, max);
    }

    public UUID getId() {
        return id;
    }

    public UUID getMesaId() {
        return mesaId;
    }

    public UUID getFichaId() {
        return fichaId;
    }

    public UUID getAutorId() {
        return autorId;
    }

    public String getAutorNome() {
        return autorNome;
    }

    public TipoAlteracaoFicha getTipo() {
        return tipo;
    }

    public String getCampo() {
        return campo;
    }

    public String getValorAnterior() {
        return valorAnterior;
    }

    public String getValorNovo() {
        return valorNovo;
    }

    public String getDetalhe() {
        return detalhe;
    }

    public Instant getOcorridoEm() {
        return ocorridoEm;
    }
}
