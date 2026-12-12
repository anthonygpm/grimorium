package io.github.anthonygpm.grimorium.sistema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Leitura + validação de definições, sem subir o Spring. */
public class LeitorDeDefinicaoTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private final LeitorDeDefinicao leitor = new LeitorDeDefinicao(json, new ValidadorDeSistema());

    public static String exemploMinimo() {
        try (InputStream entrada = LeitorDeDefinicaoTest.class.getResourceAsStream("/sistemas/exemplo-minimo.json")) {
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private ObjectNode exemplo() {
        return (ObjectNode) json.readTree(exemploMinimo());
    }

    /** Lê esperando falha e devolve os erros. */
    private List<ErroDeDefinicao> erros(Object definicao) {
        String texto = definicao instanceof String s ? s : json.writeValueAsString(definicao);
        var excecao = catchThrowableOfType(DefinicaoInvalidaException.class, () -> leitor.ler(texto));
        assertThat(excecao).as("a definição deveria ser recusada").isNotNull();
        return excecao.erros();
    }

    private static ObjectNode item(ObjectNode raiz, String lista, int indice) {
        return (ObjectNode) ((ArrayNode) raiz.get(lista)).get(indice);
    }

    @Test
    void exemploDaDocumentacaoEValido() {
        DefinicaoSistema definicao = leitor.ler(exemploMinimo());

        assertThat(definicao.id()).isEqualTo("exemplo");
        assertThat(definicao.campos()).hasSize(5);
        assertThat(definicao.derivados()).hasSize(5);
        assertThat(definicao.recursos()).extracting(DefinicaoSistema.Recurso::chaveDoMaximo)
                .containsExactly("recurso_max_pv", "recurso_max_dados_de_vida");
    }

    @Test
    void derivadoPodeUsarOutroDeclaradoMaisAbaixo() {
        // No exemplo, "atletismo" vem antes de "mod_forca" e "bonus_proficiencia".
        assertThat(leitor.ler(exemploMinimo()).derivados().getFirst().chave()).isEqualTo("atletismo");
    }

    @Test
    void jsonMalformadoViraErroLegivel() {
        assertThat(erros("{ \"formato\": 1, "))
                .singleElement()
                .satisfies(erro -> assertThat(erro.mensagem()).startsWith("JSON inválido"));
    }

    @Test
    void propriedadeComErroDeDigitacaoERecusadaComOCaminho() {
        var definicao = exemplo();
        var derivado = item(definicao, "derivados", 1);
        derivado.set("formual", derivado.remove("formula"));

        assertThat(erros(definicao)).singleElement().satisfies(erro -> {
            assertThat(erro.caminho()).isEqualTo("derivados[1].formual");
            assertThat(erro.mensagem()).contains("Propriedade desconhecida");
        });
    }

    @Test
    void formatoNaoSuportado() {
        var definicao = exemplo().put("formato", 2);

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho).containsExactly("formato");
    }

    @Test
    void cabecalhoInvalido() {
        var definicao = exemplo().put("id", "D&D 5e").put("versao", "1.0").put("nome", " ");

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho)
                .containsExactlyInAnyOrder("id", "versao", "nome");
    }

    @Test
    void chaveRepetidaEntreCampoEDerivado() {
        var definicao = exemplo();
        item(definicao, "derivados", 1).put("chave", "forca");

        assertThat(erros(definicao)).anySatisfy(erro -> {
            assertThat(erro.caminho()).isEqualTo("derivados[1].chave");
            assertThat(erro.mensagem()).contains("já foi usada");
        });
    }

    @Test
    void chaveComAcentoOuMaiusculaERecusada() {
        var definicao = exemplo();
        item(definicao, "campos", 1).put("chave", "Força");

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho).contains("campos[1].chave");
    }

    @Test
    void prefixoDeRecursoEReservado() {
        var definicao = exemplo();
        item(definicao, "derivados", 4).put("chave", "recurso_max_pv");

        assertThat(erros(definicao)).anySatisfy(erro -> assertThat(erro.mensagem()).contains("reservado"));
    }

    @Test
    void formulaComVariavelInexistente() {
        var definicao = exemplo();
        item(definicao, "derivados", 1).put("formula", "floor((forcaa - 10) / 2)");

        assertThat(erros(definicao)).singleElement().satisfies(erro -> {
            assertThat(erro.caminho()).isEqualTo("derivados[1].formula");
            assertThat(erro.mensagem()).contains("\"forcaa\"");
        });
    }

    @Test
    void formulaComFuncaoInexistente() {
        var definicao = exemplo();
        item(definicao, "derivados", 1).put("formula", "piso((forca - 10) / 2)");

        assertThat(erros(definicao)).singleElement()
                .satisfies(erro -> assertThat(erro.mensagem()).contains("Função \"piso\" não existe"));
    }

    @Test
    void maximoDeRecursoTambemEValidado() {
        var definicao = exemplo();
        item(definicao, "recursos", 0).put("maximo", "pv_maximo");

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho).containsExactly("recursos[0].maximo");
    }

    @Test
    void padraoForaDoIntervaloOuDoTipoErrado() {
        var definicao = exemplo();
        item(definicao, "campos", 1).put("padrao", 40);
        item(definicao, "campos", 3).put("padrao", 1);

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho)
                .containsExactlyInAnyOrder("campos[1].padrao", "campos[3].padrao");
    }

    @Test
    void minimoMaiorQueMaximo() {
        var definicao = exemplo();
        item(definicao, "campos", 0).put("min", 30).put("max", 1).remove("padrao");

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho).containsExactly("campos[0].min");
    }

    @Test
    void grupoNaoDeclarado() {
        var definicao = exemplo();
        item(definicao, "campos", 1).put("grupo", "atributoss");

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho).containsExactly("campos[1].grupo");
    }

    @Test
    void tipoDesconhecidoERecusado() {
        var definicao = exemplo();
        item(definicao, "campos", 1).put("tipo", "texto");

        assertThat(erros(definicao)).singleElement()
                .satisfies(erro -> assertThat(erro.caminho()).isEqualTo("campos[1].tipo"));
    }

    @Test
    void variosProblemasVoltamJuntos() {
        var definicao = exemplo().put("versao", "x");
        item(definicao, "campos", 1).put("rotulo", "");
        item(definicao, "derivados", 0).put("formula", "inexistente + 1");

        assertThat(erros(definicao)).hasSize(3);
    }

    @Test
    void sistemaSemCamposERecusado() {
        var definicao = exemplo();
        definicao.putArray("campos");
        definicao.putArray("derivados");
        definicao.putArray("recursos");

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho).containsExactly("campos");
    }

    @Test
    void rolagemDeclaradaComChavesDaFichaEAceita() {
        var definicao = exemplo();
        item(definicao, "campos", 1).put("rolagem", "1d{forca} + 1d{constituicao}");
        item(definicao, "derivados", 0).put("rolagem", "1d20+{atletismo}");

        DefinicaoSistema lida = leitor.ler(json.writeValueAsString(definicao));

        assertThat(lida.campos().get(1).rolagem()).isEqualTo("1d{forca} + 1d{constituicao}");
        assertThat(lida.derivados().getFirst().rolagem()).isEqualTo("1d20+{atletismo}");
        assertThat(lida.campos().getFirst().rolagem()).isNull();
    }

    @Test
    void rolagemComChaveInexistenteOuSemDadoERecusadaComOCaminho() {
        var definicao = exemplo();
        item(definicao, "campos", 1).put("rolagem", "1d{forca}+1d{lutaa}");
        item(definicao, "campos", 2).put("rolagem", "{constituicao}+2");
        item(definicao, "derivados", 0).put("rolagem", "1d{forca}*2");

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho, e -> e.mensagem().substring(0, 12))
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("campos[1].rolagem", "\"lutaa\" não "),
                        org.assertj.core.groups.Tuple.tuple("campos[2].rolagem", "A expressão "),
                        org.assertj.core.groups.Tuple.tuple("derivados[0].rolagem", "Expressão in"));
    }

    @Test
    void dadoDePavorPrecisaDeFacesERecursoValidosETesteSoComRolagem() {
        var definicao = exemplo();
        definicao.set("dadoDePavor", json.createObjectNode().put("campo", "pavorr").put("inicial", 7)
                .put("recurso", "sanidadee").put("custoAbracar", -1));
        definicao.set("critico", json.createObjectNode().put("iguaisMinimo", 0).put("descartarMenorCom", 1));
        item(definicao, "campos", 1).put("teste", true);

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho)
                .containsExactlyInAnyOrder("dadoDePavor.campo", "dadoDePavor.inicial", "dadoDePavor.recurso",
                        "dadoDePavor.custoAbracar", "critico.iguaisMinimo", "critico.descartarMenorCom",
                        "campos[1].teste");
    }

    @Test
    void personagemProntoComCampoInexistenteTipoErradoOuFotoInvalidaERecusado() {
        var definicao = exemplo();
        var personagens = definicao.putArray("personagens");
        var valores = json.createObjectNode().put("forca", "dezesseis").put("sorte", 3);
        personagens.addObject().put("chave", "rhiona").put("nome", "Rhiona").put("foto", "http://exemplo.com/a.png")
                .set("valoresBase", valores);
        personagens.addObject().put("chave", "rhiona").put("nome", "");

        assertThat(erros(definicao)).extracting(ErroDeDefinicao::caminho).containsExactlyInAnyOrder(
                "personagens[0].valoresBase.forca", "personagens[0].valoresBase.sorte", "personagens[0].foto",
                "personagens[1].chave", "personagens[1].nome");
    }
}
