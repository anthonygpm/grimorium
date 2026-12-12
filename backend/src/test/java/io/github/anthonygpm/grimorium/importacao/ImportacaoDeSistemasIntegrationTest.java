package io.github.anthonygpm.grimorium.importacao;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import io.github.anthonygpm.grimorium.sistema.LeitorDeDefinicaoTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Importar, atualizar e arquivar sistemas pelo site (issue #8). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ImportacaoDeSistemasIntegrationTest {

    @Autowired
    private Environment environment;

    @Autowired
    private JsonMapper json;

    private record Sessao(HttpClient cliente, UUID usuarioId) {
    }

    private URI uri(String caminho) {
        return URI.create("http://localhost:" + environment.getProperty("local.server.port") + caminho);
    }

    private HttpResponse<String> enviar(Sessao sessao, String metodo, String caminho, String corpo) throws Exception {
        var pedido = HttpRequest.newBuilder(uri(caminho)).header("Content-Type", "application/json")
                .method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo))
                .build();
        return sessao.cliente().send(pedido, HttpResponse.BodyHandlers.ofString());
    }

    private Sessao entrar(String nome) throws Exception {
        var sessao = new Sessao(HttpClient.newBuilder().cookieHandler(new CookieManager()).build(), null);
        var resposta = enviar(sessao, "POST", "/api/auth/cadastro", """
                {"nomeExibicao": "%s", "email": "importacao-%s@grimorium.dev", "senha": "senha-segura"}"""
                .formatted(nome, UUID.randomUUID()));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return new Sessao(sessao.cliente(), UUID.fromString(json.readTree(resposta.body()).get("id").asString()));
    }

    private JsonNode corpo(HttpResponse<String> resposta) {
        return json.readTree(resposta.body());
    }

    /**
     * O sistema de exemplo com id único e dois campos que nenhuma fórmula usa
     * ({@code sorte}, inteiro, e {@code inspirado}, sim/não), para os testes de atualização.
     */
    private ObjectNode definicao(String id) {
        var definicao = (ObjectNode) json.readTree(LeitorDeDefinicaoTest.exemploMinimo());
        definicao.put("id", id);
        var campos = (ArrayNode) definicao.get("campos");
        campos.add(json.createObjectNode().put("chave", "sorte").put("rotulo", "Sorte").put("tipo", "inteiro"));
        campos.add(json.createObjectNode().put("chave", "inspirado").put("rotulo", "Inspirado").put("tipo", "booleano"));
        return definicao;
    }

    private static String idUnico() {
        return "imp-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private String importar(Sessao sessao) throws Exception {
        String id = idUnico();
        var resposta = enviar(sessao, "POST", "/api/sistemas", definicao(id).toString());
        assertThat(resposta.statusCode()).isEqualTo(201);
        return id;
    }

    private HttpResponse<String> criarMesa(Sessao sessao, String sistema) throws Exception {
        return enviar(sessao, "POST", "/api/mesas", "{\"nome\": \"Mesa\", \"sistema\": \"" + sistema + "\"}");
    }

    private UUID idDe(HttpResponse<String> resposta) {
        return UUID.fromString(corpo(resposta).get("id").asString());
    }

    private JsonNode resumoNaLista(Sessao sessao, String id) throws Exception {
        for (JsonNode sistema : corpo(enviar(sessao, "GET", "/api/sistemas", null))) {
            if (sistema.get("id").asString().equals(id)) {
                return sistema;
            }
        }
        throw new AssertionError("Sistema " + id + " não está na lista.");
    }

    @Test
    void importadoApareceParaTodosESoQuemImportouVeComoSeu() throws Exception {
        var autora = entrar("Autora");
        var outro = entrar("Outro");
        String id = idUnico();

        var resposta = enviar(autora, "POST", "/api/sistemas", definicao(id).toString());

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThat(corpo(resposta).get("meu").asBoolean()).isTrue();
        assertThat(corpo(resposta).get("embutido").asBoolean()).isFalse();
        assertThat(corpo(resposta).get("autorNome").asString()).isEqualTo("Autora");

        var naListaDoOutro = resumoNaLista(outro, id);
        assertThat(naListaDoOutro.get("meu").asBoolean()).isFalse();
        assertThat(naListaDoOutro.get("arquivado").asBoolean()).isFalse();
        assertThat(resumoNaLista(outro, "dnd5e").get("embutido").asBoolean()).isTrue();
        // Qualquer usuário cria mesa com o sistema importado.
        assertThat(criarMesa(outro, id).statusCode()).isEqualTo(201);
    }

    @Test
    void definicaoComProblemasVoltaComOCaminhoDeCadaErro() throws Exception {
        var autora = entrar("Autora");
        var semNome = definicao(idUnico());
        semNome.remove("nome");

        var invalida = enviar(autora, "POST", "/api/sistemas", semNome.toString());
        var malformado = enviar(autora, "POST", "/api/sistemas", "{\"formato\": 1,");

        assertThat(invalida.statusCode()).isEqualTo(400);
        List<String> caminhos = new ArrayList<>();
        corpo(invalida).get("erros").forEach(erro -> caminhos.add(erro.get("caminho").asString()));
        assertThat(caminhos).contains("nome");
        assertThat(malformado.statusCode()).isEqualTo(400);
        assertThat(corpo(malformado).get("erros")).isNotEmpty();
    }

    @Test
    void idJaUsadoDaConflito() throws Exception {
        var autora = entrar("Autora");
        String id = importar(autora);

        assertThat(enviar(autora, "POST", "/api/sistemas", definicao(id).toString()).statusCode()).isEqualTo(409);
        assertThat(enviar(autora, "POST", "/api/sistemas", definicao("dnd5e").toString()).statusCode()).isEqualTo(409);
    }

    @Test
    void soQuemImportouAtualizaEArquivaEEmbutidoNaoMuda() throws Exception {
        var autora = entrar("Autora");
        var outro = entrar("Outro");
        String id = importar(autora);
        var novaVersao = definicao(id).put("versao", "1.1.0").toString();

        assertThat(enviar(outro, "PUT", "/api/sistemas/" + id, novaVersao).statusCode()).isEqualTo(403);
        assertThat(enviar(outro, "PUT", "/api/sistemas/" + id + "/arquivado", "{\"arquivado\": true}").statusCode())
                .isEqualTo(403);
        assertThat(enviar(autora, "PUT", "/api/sistemas/dnd5e/arquivado", "{\"arquivado\": true}").statusCode())
                .isEqualTo(403);
        assertThat(enviar(autora, "PUT", "/api/sistemas/nao-existe/arquivado", "{\"arquivado\": true}").statusCode())
                .isEqualTo(404);
    }

    @Test
    void idNaoMudaNaAtualizacao() throws Exception {
        var autora = entrar("Autora");
        String id = importar(autora);

        var resposta = enviar(autora, "PUT", "/api/sistemas/" + id, definicao(idUnico()).toString());

        assertThat(resposta.statusCode()).isEqualTo(400);
        assertThat(corpo(resposta).get("erros").get(0).get("caminho").asString()).isEqualTo("id");
    }

    @Test
    void arquivadoSomeDeMesaNovaMasAsMesasQueJaUsamContinuam() throws Exception {
        var autora = entrar("Autora");
        String id = importar(autora);
        UUID mesaId = idDe(criarMesa(autora, id));

        var arquivar = enviar(autora, "PUT", "/api/sistemas/" + id + "/arquivado", "{\"arquivado\": true}");

        assertThat(arquivar.statusCode()).isEqualTo(200);
        assertThat(corpo(arquivar).get("arquivado").asBoolean()).isTrue();
        assertThat(resumoNaLista(autora, id).get("arquivado").asBoolean()).isTrue();
        assertThat(criarMesa(autora, id).statusCode()).isEqualTo(400);
        assertThat(enviar(autora, "POST", "/api/mesas/" + mesaId + "/fichas",
                "{\"nome\": \"Ainda funciona\", \"valoresBase\": {\"nivel\": 2}}").statusCode()).isEqualTo(201);

        assertThat(enviar(autora, "PUT", "/api/sistemas/" + id + "/arquivado", "{\"arquivado\": false}").statusCode())
                .isEqualTo(200);
        assertThat(criarMesa(autora, id).statusCode()).isEqualTo(201);
    }

    @Test
    void atualizacaoSemFichasAfetadasValeNaHora() throws Exception {
        var autora = entrar("Autora");
        String id = importar(autora);
        UUID mesaId = idDe(criarMesa(autora, id));
        assertThat(enviar(autora, "POST", "/api/mesas/" + mesaId + "/fichas",
                "{\"nome\": \"Thorin\", \"valoresBase\": {\"nivel\": 4, \"sorte\": 2}}").statusCode()).isEqualTo(201);
        var novaVersao = definicao(id).put("versao", "1.1.0").put("nome", "Exemplo revisado");

        var resposta = enviar(autora, "PUT", "/api/sistemas/" + id, novaVersao.toString());

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(corpo(resposta).get("fichasAjustadas").asInt()).isZero();
        assertThat(corpo(resposta).get("sistema").get("versao").asString()).isEqualTo("1.1.0");
        assertThat(corpo(enviar(autora, "GET", "/api/sistemas/" + id, null)).get("nome").asString())
                .isEqualTo("Exemplo revisado");
    }

    @Test
    void campoRemovidoOuComTipoNovoPedeConfirmacaoEDepoisVoltaAoPadrao() throws Exception {
        var autora = entrar("Autora");
        String id = importar(autora);
        UUID mesaId = idDe(criarMesa(autora, id));
        var criada = enviar(autora, "POST", "/api/mesas/" + mesaId + "/fichas", """
                {"nome": "Thorin", "valoresBase": {"nivel": 3, "forca": 16, "sorte": 4, "inspirado": true}}""");
        assertThat(criada.statusCode()).isEqualTo(201);
        UUID fichaId = idDe(criada);

        // Versão 2: "sorte" sai e "inspirado" passa de sim/não para número.
        var v2 = definicao(id).put("versao", "2.0.0");
        var campos = (ArrayNode) v2.get("campos");
        for (int i = campos.size() - 1; i >= 0; i--) {
            String chave = campos.get(i).get("chave").asString();
            if (chave.equals("sorte")) {
                campos.remove(i);
            } else if (chave.equals("inspirado")) {
                ((ObjectNode) campos.get(i)).put("tipo", "inteiro");
            }
        }

        var semConfirmar = enviar(autora, "PUT", "/api/sistemas/" + id, v2.toString());

        assertThat(semConfirmar.statusCode()).isEqualTo(409);
        var impacto = corpo(semConfirmar).get("impactos").get(0);
        assertThat(impacto.get("fichaId").asString()).isEqualTo(fichaId.toString());
        assertThat(impacto.get("fichaNome").asString()).isEqualTo("Thorin");
        List<String> chaves = new ArrayList<>();
        impacto.get("campos").forEach(campo -> chaves.add(campo.get("chave").asString()));
        assertThat(chaves).containsExactlyInAnyOrder("sorte", "inspirado");
        // Nada foi salvo antes da confirmação.
        assertThat(corpo(enviar(autora, "GET", "/api/sistemas/" + id, null)).get("versao").asString()).isEqualTo("1.0.0");

        var confirmada = enviar(autora, "PUT", "/api/sistemas/" + id + "?confirmar=true", v2.toString());

        assertThat(confirmada.statusCode()).isEqualTo(200);
        assertThat(corpo(confirmada).get("fichasAjustadas").asInt()).isEqualTo(1);
        var valores = corpo(enviar(autora, "GET", "/api/mesas/" + mesaId + "/fichas/" + fichaId, null)).get("valoresBase");
        assertThat(valores.has("sorte")).isFalse();
        assertThat(valores.has("inspirado")).isFalse();
        assertThat(valores.get("forca").asInt()).isEqualTo(16);

        List<String> camposNoHistorico = new ArrayList<>();
        corpo(enviar(autora, "GET", "/api/mesas/" + mesaId + "/fichas/" + fichaId + "/historico", null))
                .forEach(registro -> {
                    if (registro.get("tipo").asString().equals("VALOR_BASE")) {
                        camposNoHistorico.add(registro.get("campo").asString());
                    }
                });
        assertThat(camposNoHistorico).containsExactlyInAnyOrder("sorte", "inspirado");
    }
}
