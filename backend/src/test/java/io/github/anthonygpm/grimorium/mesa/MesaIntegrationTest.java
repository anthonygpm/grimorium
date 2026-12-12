package io.github.anthonygpm.grimorium.mesa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.springframework.dao.DataIntegrityViolationException;

import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Fluxo HTTP completo de mesas: criação, listagem isolada por participação,
 * visualização e garantia de mestre único por mesa no PostgreSQL.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MesaIntegrationTest {

    @Autowired
    private Environment environment;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private MesaRepository mesas;

    @Autowired
    private ParticipacaoRepository participacoes;

    @Autowired
    private UsuarioRepository usuarios;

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
        return navegador.send(HttpRequest.newBuilder(uri(caminho)).DELETE().build(), HttpResponse.BodyHandlers.ofString());
    }

    private UUID cadastrarELogar(HttpClient navegador, String nome) throws Exception {
        String email = "mesa-" + UUID.randomUUID() + "@grimorium.dev";
        String body = """
                {"nomeExibicao": "%s", "email": "%s", "senha": "senha-segura"}""".formatted(nome, email);
        var resposta = post(navegador, "/api/auth/cadastro", body);
        assertThat(resposta.statusCode()).isEqualTo(201);
        return UUID.fromString(jsonMapper.readTree(resposta.body()).get("id").asString());
    }

    private JsonNode criarMesa(HttpClient navegador, String nome, String sistema) throws Exception {
        var resposta = post(navegador, "/api/mesas", """
                {"nome": "%s", "sistema": "%s"}""".formatted(nome, sistema));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return jsonMapper.readTree(resposta.body());
    }

    @Test
    void semLoginEndpointsDeMesasDao401() throws Exception {
        var anonimo = novoNavegador();

        assertThat(get(anonimo, "/api/mesas").statusCode()).isEqualTo(401);
        assertThat(get(anonimo, "/api/mesas/" + UUID.randomUUID()).statusCode()).isEqualTo(401);
        assertThat(post(anonimo, "/api/mesas", "{\"nome\":\"Teste\",\"sistema\":\"dnd5e\"}").statusCode())
                .isEqualTo(401);
    }

    @Test
    void criarMesaDefineCriadorComoMestre() throws Exception {
        var mestre = novoNavegador();
        UUID mestreId = cadastrarELogar(mestre, "Mestre");

        JsonNode criada = criarMesa(mestre, "  A Mina Perdida  ", "dnd5e");

        assertThat(criada.get("nome").asString()).isEqualTo("A Mina Perdida");
        assertThat(criada.get("sistema").asString()).isEqualTo("dnd5e");
        assertThat(criada.get("meuPapel").asString()).isEqualTo("MESTRE");
        assertThat(criada.get("participantes")).hasSize(1);
        assertThat(criada.get("participantes").get(0).get("usuarioId").asString()).isEqualTo(mestreId.toString());
        assertThat(criada.get("participantes").get(0).get("papel").asString()).isEqualTo("MESTRE");
    }

    @Test
    void usuarioSoVeMesasDasQuaisParticipa() throws Exception {
        var alice = novoNavegador();
        var bob = novoNavegador();
        cadastrarELogar(alice, "Alice");
        cadastrarELogar(bob, "Bob");

        JsonNode mesaAlice = criarMesa(alice, "Campanha da Alice", "dnd5e");
        JsonNode mesaBob = criarMesa(bob, "Campanha do Bob", "dnd5e");
        String mesaAliceId = mesaAlice.get("id").asString();
        String mesaBobId = mesaBob.get("id").asString();

        var listaAlice = get(alice, "/api/mesas");
        assertThat(listaAlice.statusCode()).isEqualTo(200);
        JsonNode mesasAlice = jsonMapper.readTree(listaAlice.body());
        assertThat(mesasAlice).hasSize(1);
        assertThat(mesasAlice.get(0).get("id").asString()).isEqualTo(mesaAliceId);

        assertThat(get(bob, "/api/mesas/" + mesaAliceId).statusCode()).isEqualTo(404);
        assertThat(get(alice, "/api/mesas/" + mesaBobId).statusCode()).isEqualTo(404);
        assertThat(get(alice, "/api/mesas/" + UUID.randomUUID()).statusCode()).isEqualTo(404);
    }

    @Test
    void jogadorParticipanteListaEVeAMesaComSeuPapel() throws Exception {
        var mestre = novoNavegador();
        var jogador = novoNavegador();
        cadastrarELogar(mestre, "Mestre");
        UUID jogadorId = cadastrarELogar(jogador, "Guerreiro");

        UUID mesaId = UUID.fromString(criarMesa(mestre, "Curse of Strahd", "dnd5e").get("id").asString());
        participacoes.save(new Participacao(
                mesas.findById(mesaId).orElseThrow(),
                usuarios.findById(jogadorId).orElseThrow(),
                Papel.JOGADOR));

        JsonNode listaJogador = jsonMapper.readTree(get(jogador, "/api/mesas").body());
        assertThat(listaJogador).hasSize(1);
        assertThat(listaJogador.get(0).get("id").asString()).isEqualTo(mesaId.toString());
        assertThat(listaJogador.get(0).get("papel").asString()).isEqualTo("JOGADOR");

        var detalheResp = get(jogador, "/api/mesas/" + mesaId);
        assertThat(detalheResp.statusCode()).isEqualTo(200);
        JsonNode detalhe = jsonMapper.readTree(detalheResp.body());
        assertThat(detalhe.get("meuPapel").asString()).isEqualTo("JOGADOR");
        assertThat(detalhe.get("participantes")).hasSize(2);
    }

    @Test
    void dadosInvalidosDao400ComOsCampos() throws Exception {
        var navegador = novoNavegador();
        cadastrarELogar(navegador, "Mestre");

        var resposta = post(navegador, "/api/mesas", """
                {"nome": "A", "sistema": "D&D 5e"}""");

        assertThat(resposta.statusCode()).isEqualTo(400);
        assertThat(resposta.body()).contains("nome", "sistema");
    }

    @Test
    void sistemaInexistenteDa400NoCampoSistema() throws Exception {
        var navegador = novoNavegador();
        cadastrarELogar(navegador, "Mestre");

        var resposta = post(navegador, "/api/mesas", """
                {"nome": "Mesa Nova", "sistema": "sistema-que-nao-existe"}""");

        assertThat(resposta.statusCode()).isEqualTo(400);
        assertThat(resposta.body()).contains("\"sistema\"", "não encontrado");
    }

    @Test
    void bancoImpedeDoisMestresNaMesmaMesa() throws Exception {
        var mestre = novoNavegador();
        var outroUsuario = novoNavegador();
        cadastrarELogar(mestre, "Mestre Original");
        UUID outroId = cadastrarELogar(outroUsuario, "Segundo Mestre");

        UUID mesaId = UUID.fromString(criarMesa(mestre, "Mesa Única", "dnd5e").get("id").asString());
        var segundaMestria = new Participacao(
                mesas.findById(mesaId).orElseThrow(),
                usuarios.findById(outroId).orElseThrow(),
                Papel.MESTRE);

        assertThatThrownBy(() -> participacoes.saveAndFlush(segundaMestria))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void soOMestreExcluiAMesaETudoQueHaNelaSaiJunto() throws Exception {
        var mestre = novoNavegador();
        var jogador = novoNavegador();
        cadastrarELogar(mestre, "Mestre");
        UUID jogadorId = cadastrarELogar(jogador, "Ladina");

        UUID mesaId = UUID.fromString(criarMesa(mestre, "Mesa criada por engano", "dnd5e").get("id").asString());
        participacoes.save(new Participacao(
                mesas.findById(mesaId).orElseThrow(),
                usuarios.findById(jogadorId).orElseThrow(),
                Papel.JOGADOR));
        var ficha = post(mestre, "/api/mesas/" + mesaId + "/fichas", """
                {"nome": "Goblin", "donoId": null, "valoresBase": {}}""");
        assertThat(ficha.statusCode()).isEqualTo(201);
        assertThat(post(mestre, "/api/mesas/" + mesaId + "/convite", "").statusCode()).isEqualTo(201);

        assertThat(delete(jogador, "/api/mesas/" + mesaId).statusCode()).isEqualTo(403);
        assertThat(mesas.findById(mesaId)).isPresent();

        assertThat(delete(mestre, "/api/mesas/" + mesaId).statusCode()).isEqualTo(204);

        assertThat(mesas.findById(mesaId)).isEmpty();
        assertThat(participacoes.listarParticipantesDaMesa(mesaId)).isEmpty();
        assertThat(get(mestre, "/api/mesas/" + mesaId).statusCode()).isEqualTo(404);
        assertThat(jsonMapper.readTree(get(mestre, "/api/mesas").body())).isEmpty();
        assertThat(jsonMapper.readTree(get(jogador, "/api/mesas").body())).isEmpty();
        assertThat(delete(mestre, "/api/mesas/" + mesaId).statusCode()).isEqualTo(404);
    }
}
