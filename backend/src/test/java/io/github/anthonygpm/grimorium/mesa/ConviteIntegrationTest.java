package io.github.anthonygpm.grimorium.mesa;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Fluxo HTTP completo de convites por link, entrada de jogadores,
 * revogação e remoção de participantes.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConviteIntegrationTest {

    @Autowired
    private Environment environment;

    @Autowired
    private JsonMapper jsonMapper;

    private URI uri(String caminho) {
        return URI.create("http://localhost:" + environment.getProperty("local.server.port") + caminho);
    }

    private HttpClient novoNavegador() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    private HttpResponse<String> get(HttpClient navegador, String caminho) throws Exception {
        return navegador.send(HttpRequest.newBuilder(uri(caminho)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(HttpClient navegador, String caminho, String json) throws Exception {
        var request = HttpRequest.newBuilder(uri(caminho))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return navegador.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> delete(HttpClient navegador, String caminho) throws Exception {
        var request = HttpRequest.newBuilder(uri(caminho)).DELETE().build();
        return navegador.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private UUID cadastrarELogar(HttpClient navegador, String nome) throws Exception {
        String email = "convite-" + UUID.randomUUID() + "@grimorium.dev";
        String body = """
                {"nomeExibicao": "%s", "email": "%s", "senha": "senha-segura"}""".formatted(nome, email);
        var resposta = post(navegador, "/api/auth/cadastro", body);
        assertThat(resposta.statusCode()).isEqualTo(201);
        return UUID.fromString(jsonMapper.readTree(resposta.body()).get("id").asString());
    }

    private String criarMesa(HttpClient navegador, String nome, String sistema) throws Exception {
        var resposta = post(navegador, "/api/mesas", """
                {"nome": "%s", "sistema": "%s"}""".formatted(nome, sistema));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return jsonMapper.readTree(resposta.body()).get("id").asString();
    }

    private String gerarConvite(HttpClient navegador, String mesaId) throws Exception {
        var resposta = post(navegador, "/api/mesas/" + mesaId + "/convite", "");
        assertThat(resposta.statusCode()).isEqualTo(201);
        JsonNode json = jsonMapper.readTree(resposta.body());
        assertThat(json.get("ativo").asBoolean()).isTrue();
        return json.get("token").asString();
    }

    @Test
    void previewEhPublicoMasEntrarExigeLogin() throws Exception {
        var mestre = novoNavegador();
        cadastrarELogar(mestre, "Mestre");
        String mesaId = criarMesa(mestre, "Baróvia", "dnd5e");
        String token = gerarConvite(mestre, mesaId);

        var anonimo = novoNavegador();
        var preview = get(anonimo, "/api/convites/" + token);
        assertThat(preview.statusCode()).isEqualTo(200);
        JsonNode dados = jsonMapper.readTree(preview.body());
        assertThat(dados.get("mesaNome").asString()).isEqualTo("Baróvia");
        assertThat(dados.get("sistema").asString()).isEqualTo("dnd5e");

        assertThat(post(anonimo, "/api/convites/" + token + "/entrar", "").statusCode()).isEqualTo(401);
    }

    @Test
    void usuarioLogadoEntraComoJogadorEVeAMesa() throws Exception {
        var mestre = novoNavegador();
        var jogador = novoNavegador();
        cadastrarELogar(mestre, "Mestre");
        cadastrarELogar(jogador, "Ladino");
        String mesaId = criarMesa(mestre, "Águas Profundas", "dnd5e");
        String token = gerarConvite(mestre, mesaId);

        var entrada = post(jogador, "/api/convites/" + token + "/entrar", "");
        assertThat(entrada.statusCode()).isEqualTo(200);
        JsonNode detalhe = jsonMapper.readTree(entrada.body());
        assertThat(detalhe.get("id").asString()).isEqualTo(mesaId);
        assertThat(detalhe.get("meuPapel").asString()).isEqualTo("JOGADOR");
        assertThat(detalhe.get("participantes")).hasSize(2);

        JsonNode lista = jsonMapper.readTree(get(jogador, "/api/mesas").body());
        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).get("papel").asString()).isEqualTo("JOGADOR");
        assertThat(get(jogador, "/api/mesas/" + mesaId).statusCode()).isEqualTo(200);
    }

    @Test
    void entrarDuasVezesNaoDuplicaParticipacaoNemMudaPapelDoMestre() throws Exception {
        var mestre = novoNavegador();
        var jogador = novoNavegador();
        cadastrarELogar(mestre, "Mestre");
        cadastrarELogar(jogador, "Clérigo");
        String mesaId = criarMesa(mestre, "Eberron", "dnd5e");
        String token = gerarConvite(mestre, mesaId);

        assertThat(post(jogador, "/api/convites/" + token + "/entrar", "").statusCode()).isEqualTo(200);
        var segundaVez = post(jogador, "/api/convites/" + token + "/entrar", "");
        assertThat(segundaVez.statusCode()).isEqualTo(200);
        assertThat(jsonMapper.readTree(segundaVez.body()).get("participantes")).hasSize(2);

        var mestreNoLink = post(mestre, "/api/convites/" + token + "/entrar", "");
        assertThat(mestreNoLink.statusCode()).isEqualTo(200);
        JsonNode detalheMestre = jsonMapper.readTree(mestreNoLink.body());
        assertThat(detalheMestre.get("meuPapel").asString()).isEqualTo("MESTRE");
        assertThat(detalheMestre.get("participantes")).hasSize(2);
    }

    @Test
    void tokenRevogadoNaoFunciona() throws Exception {
        var mestre = novoNavegador();
        var jogador = novoNavegador();
        cadastrarELogar(mestre, "Mestre");
        cadastrarELogar(jogador, "Mago");
        String mesaId = criarMesa(mestre, "Ordem", "ordem-paranormal");
        String token = gerarConvite(mestre, mesaId);

        assertThat(delete(mestre, "/api/mesas/" + mesaId + "/convite").statusCode()).isEqualTo(204);

        JsonNode estado = jsonMapper.readTree(get(mestre, "/api/mesas/" + mesaId + "/convite").body());
        assertThat(estado.get("ativo").asBoolean()).isFalse();

        assertThat(get(jogador, "/api/convites/" + token).statusCode()).isEqualTo(404);
        assertThat(post(jogador, "/api/convites/" + token + "/entrar", "").statusCode()).isEqualTo(404);
    }

    @Test
    void gerarNovoConviteRevogaOAnterior() throws Exception {
        var mestre = novoNavegador();
        var jogador = novoNavegador();
        cadastrarELogar(mestre, "Mestre");
        cadastrarELogar(jogador, "Bardo");
        String mesaId = criarMesa(mestre, "Forgotten", "dnd5e");
        String antigo = gerarConvite(mestre, mesaId);
        String novo = gerarConvite(mestre, mesaId);

        assertThat(novo).isNotEqualTo(antigo);
        assertThat(get(jogador, "/api/convites/" + antigo).statusCode()).isEqualTo(404);
        assertThat(post(jogador, "/api/convites/" + antigo + "/entrar", "").statusCode()).isEqualTo(404);
        assertThat(post(jogador, "/api/convites/" + novo + "/entrar", "").statusCode()).isEqualTo(200);
    }

    @Test
    void apenasMestreGerenciaConviteERemoveJogadores() throws Exception {
        var mestre = novoNavegador();
        var jogador = novoNavegador();
        var estranho = novoNavegador();
        cadastrarELogar(mestre, "Mestre");
        UUID jogadorId = cadastrarELogar(jogador, "Paladino");
        cadastrarELogar(estranho, "Estranho");
        String mesaId = criarMesa(mestre, "Taverna", "dnd5e");
        String token = gerarConvite(mestre, mesaId);

        post(jogador, "/api/convites/" + token + "/entrar", "");

        assertThat(get(jogador, "/api/mesas/" + mesaId + "/convite").statusCode()).isEqualTo(403);
        assertThat(post(jogador, "/api/mesas/" + mesaId + "/convite", "").statusCode()).isEqualTo(403);
        assertThat(delete(jogador, "/api/mesas/" + mesaId + "/convite").statusCode()).isEqualTo(403);
        assertThat(delete(jogador, "/api/mesas/" + mesaId + "/participantes/" + jogadorId).statusCode())
                .isEqualTo(403);

        assertThat(get(estranho, "/api/mesas/" + mesaId + "/convite").statusCode()).isEqualTo(404);
        assertThat(post(estranho, "/api/mesas/" + mesaId + "/convite", "").statusCode()).isEqualTo(404);
        assertThat(delete(estranho, "/api/mesas/" + mesaId + "/participantes/" + jogadorId).statusCode())
                .isEqualTo(404);
    }

    @Test
    void mestrePodeRemoverJogadorMasNaoASiMesmo() throws Exception {
        var mestre = novoNavegador();
        var jogador = novoNavegador();
        UUID mestreId = cadastrarELogar(mestre, "Mestre");
        UUID jogadorId = cadastrarELogar(jogador, "Patrulheiro");
        String mesaId = criarMesa(mestre, "Floresta", "dnd5e");
        String token = gerarConvite(mestre, mesaId);

        post(jogador, "/api/convites/" + token + "/entrar", "");

        assertThat(delete(mestre, "/api/mesas/" + mesaId + "/participantes/" + mestreId).statusCode())
                .isEqualTo(409);

        assertThat(delete(mestre, "/api/mesas/" + mesaId + "/participantes/" + jogadorId).statusCode())
                .isEqualTo(204);

        assertThat(jsonMapper.readTree(get(jogador, "/api/mesas").body())).isEmpty();
        assertThat(get(jogador, "/api/mesas/" + mesaId).statusCode()).isEqualTo(404);
    }
}
