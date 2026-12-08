package io.github.anthonygpm.grimorium.sistema;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.sistema.SistemaService.ResultadoSincronizacao;
import io.github.anthonygpm.grimorium.usuario.Usuario;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;

@SpringBootTest
@Transactional
class SistemasEmbutidosTest {

    @Autowired
    private SistemaService servico;

    @Autowired
    private SistemaRepository sistemas;

    @Autowired
    private UsuarioRepository usuarios;

    private static String dnd5e() {
        try (InputStream entrada = SistemasEmbutidosTest.class.getResourceAsStream("/sistemas-embutidos/dnd5e.json")) {
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void dnd5eJaEstaNoBancoDepoisDaInicializacao() {
        var sistema = sistemas.findBySlug("dnd5e").orElseThrow();

        assertThat(sistema.getNome()).isEqualTo("D&D 5e");
        assertThat(sistema.getAutorId()).isNull();
        assertThat(servico.definicaoDe("dnd5e")).get()
                .satisfies(definicao -> assertThat(definicao.derivados()).isNotEmpty());
    }

    @Test
    void reiniciarSemMudarAVersaoNaoAlteraNada() {
        assertThat(servico.sincronizarEmbutido(dnd5e())).isEqualTo(ResultadoSincronizacao.JA_ATUALIZADO);
    }

    @Test
    void versaoNovaAtualizaOSistemaEmbutido() {
        String versaoNova = dnd5e().replace("\"versao\": \"1.0.0\"", "\"versao\": \"9.9.9\"");

        assertThat(servico.sincronizarEmbutido(versaoNova)).isEqualTo(ResultadoSincronizacao.ATUALIZADO);
        assertThat(sistemas.findBySlug("dnd5e").orElseThrow().getVersao()).isEqualTo("9.9.9");
    }

    @Test
    void sistemaImportadoPorMestreNuncaESobrescrito() {
        var mestre = usuarios.save(Usuario.comSenha("Mestre", "mestre-embutido@grimorium.dev", "{noop}x"));
        String idDoMestre = "sistema-do-mestre";
        String json = LeitorDeDefinicaoTest.exemploMinimo().replace("\"id\": \"exemplo\"", "\"id\": \"" + idDoMestre + "\"");
        servico.criar(json, mestre.getId());

        String outraVersao = json.replace("\"versao\": \"1.0.0\"", "\"versao\": \"2.0.0\"");

        assertThat(servico.sincronizarEmbutido(outraVersao))
                .isEqualTo(ResultadoSincronizacao.IGNORADO_PERTENCE_A_UM_MESTRE);
        assertThat(sistemas.findBySlug(idDoMestre).orElseThrow().getVersao()).isEqualTo("1.0.0");
    }
}
