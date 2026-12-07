package io.github.anthonygpm.grimorium.sistema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.erro.ConflitoException;

/** Salvar e ler de volta do PostgreSQL (coluna JSONB). */
@SpringBootTest
@Transactional
class SistemaServiceTest {

    @Autowired
    private SistemaService servico;

    @Autowired
    private SistemaRepository sistemas;

    /** Cada teste usa um id próprio, para não colidir com dados de outros testes. */
    private static String exemploComIdUnico() {
        String id = "teste-" + UUID.randomUUID().toString().substring(0, 8);
        return LeitorDeDefinicaoTest.exemploMinimo().replace("\"id\": \"exemplo\"", "\"id\": \"" + id + "\"");
    }

    @Test
    void salvaEDevolveADefinicaoIgual() {
        var sistema = servico.criar(exemploComIdUnico(), null);

        var lido = servico.definicaoDe(sistema.getSlug()).orElseThrow();

        assertThat(lido.nome()).isEqualTo("Sistema de exemplo");
        assertThat(lido.campos()).hasSize(5);
        assertThat(lido.campos().get(1).tipo()).isEqualTo(DefinicaoSistema.TipoCampo.INTEIRO);
        assertThat(lido.campos().get(3).padrao()).isEqualTo(false);
        assertThat(lido.recursos().getFirst().maximo()).isEqualTo("pv_max");
        assertThat(sistemas.findById(sistema.getId())).get()
                .satisfies(s -> assertThat(s.getVersao()).isEqualTo("1.0.0"));
    }

    @Test
    void idRepetidoDaConflito() {
        String json = exemploComIdUnico();
        servico.criar(json, null);

        assertThatThrownBy(() -> servico.criar(json, null)).isInstanceOf(ConflitoException.class);
    }

    @Test
    void definicaoInvalidaNaoESalva() {
        long antes = sistemas.count();

        assertThatThrownBy(() -> servico.criar("{\"formato\": 1}", null))
                .isInstanceOf(DefinicaoInvalidaException.class);
        assertThat(sistemas.count()).isEqualTo(antes);
    }
}
