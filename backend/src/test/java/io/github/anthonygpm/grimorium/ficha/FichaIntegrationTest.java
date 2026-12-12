package io.github.anthonygpm.grimorium.ficha;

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

import io.github.anthonygpm.grimorium.mesa.MesaRepository;
import io.github.anthonygpm.grimorium.mesa.Papel;
import io.github.anthonygpm.grimorium.mesa.Participacao;
import io.github.anthonygpm.grimorium.mesa.ParticipacaoRepository;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** API de fichas por HTTP: criação, edição, visibilidade e integração com o estado ao vivo. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FichaIntegrationTest {

    @Autowired
    private Environment environment;

    @Autowired
    private JsonMapper json;

    @Autowired
    private MesaRepository mesas;

    @Autowired
    private ParticipacaoRepository participacoes;

    @Autowired
    private UsuarioRepository usuarios;

    private static final String GUERREIRO = """
            {"nivel": 5, "dado_de_vida": 10, "forca": 16, "destreza": 14, "constituicao": 15,
             "prof_atletismo": true, "ca_armadura": 16, "limite_destreza_ca": 0, "bonus_escudo": 2}""";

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
                {"nomeExibicao": "%s", "email": "ficha-%s@grimorium.dev", "senha": "senha-segura"}"""
                .formatted(nome, UUID.randomUUID()));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return new Sessao(sessao.cliente(), UUID.fromString(json.readTree(resposta.body()).get("id").asString()));
    }

    private UUID criarMesa(Sessao mestre) throws Exception {
        var resposta = enviar(mestre, "POST", "/api/mesas", "{\"nome\": \"Mesa\", \"sistema\": \"dnd5e\"}");
        assertThat(resposta.statusCode()).isEqualTo(201);
        return UUID.fromString(json.readTree(resposta.body()).get("id").asString());
    }

    private void adicionarJogador(UUID mesaId, Sessao jogador) {
        participacoes.save(new Participacao(mesas.findById(mesaId).orElseThrow(),
                usuarios.findById(jogador.usuarioId()).orElseThrow(), Papel.JOGADOR));
    }

    private HttpResponse<String> criarFicha(Sessao sessao, UUID mesaId, String corpo) throws Exception {
        return enviar(sessao, "POST", "/api/mesas/" + mesaId + "/fichas", corpo);
    }

    private JsonNode corpo(HttpResponse<String> resposta) {
        return json.readTree(resposta.body());
    }

    @Test
    void jogadorCriaAPropriaFichaComValoresCalculados() throws Exception {
        var mestre = entrar("Mestre");
        var jogador = entrar("Jogador");
        UUID mesaId = criarMesa(mestre);
        adicionarJogador(mesaId, jogador);

        var resposta = criarFicha(jogador, mesaId, "{\"nome\": \"Thordin\", \"valoresBase\": " + GUERREIRO + "}");

        assertThat(resposta.statusCode()).isEqualTo(201);
        JsonNode ficha = corpo(resposta);
        assertThat(ficha.get("donoId").asString()).isEqualTo(jogador.usuarioId().toString());
        assertThat(ficha.get("sistema").asString()).isEqualTo("dnd5e");
        assertThat(ficha.get("valoresBase").get("forca").asInt()).isEqualTo(16);
        assertThat(ficha.get("calculados").get("atletismo").asInt()).isEqualTo(6);
        assertThat(ficha.get("calculados").get("ca").asInt()).isEqualTo(18);
        assertThat(ficha.get("calculados").get("pv_max").asInt()).isEqualTo(44);
    }

    @Test
    void estadoAoVivoNasceJuntoComAFichaComPvCheio() throws Exception {
        var mestre = entrar("Mestre");
        UUID mesaId = criarMesa(mestre);

        String fichaId = corpo(criarFicha(mestre, mesaId, "{\"nome\": \"Ogro\", \"valoresBase\": " + GUERREIRO + "}"))
                .get("id").asString();

        JsonNode estados = corpo(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/estados", null));
        assertThat(estados).singleElement().satisfies(estado -> {
            assertThat(estado.get("fichaId").asString()).isEqualTo(fichaId);
            assertThat(estado.get("nomePersonagem").asString()).isEqualTo("Ogro");
            assertThat(estado.get("pvAtual").asInt()).isEqualTo(44);
        });
    }

    @Test
    void editarFichaAtualizaMaximosDoEstadoSemMexerNoDano() throws Exception {
        var mestre = entrar("Mestre");
        UUID mesaId = criarMesa(mestre);
        String fichaId = corpo(criarFicha(mestre, mesaId, "{\"nome\": \"Kael\", \"valoresBase\": " + GUERREIRO + "}"))
                .get("id").asString();
        enviar(mestre, "POST", "/api/mesas/" + mesaId + "/estados/" + fichaId + "/dano", "{\"valor\": 10}");

        // Sobe para o nível 6: +6 (média do d10) +2 (CON) = 52 PV máximos.
        String nivel6 = GUERREIRO.replace("\"nivel\": 5", "\"nivel\": 6");
        var resposta = enviar(mestre, "PUT", "/api/mesas/" + mesaId + "/fichas/" + fichaId,
                "{\"nome\": \"Kael, o Bravo\", \"valoresBase\": " + nivel6 + "}");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(corpo(resposta).get("calculados").get("pv_max").asInt()).isEqualTo(52);
        JsonNode estado = corpo(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/estados", null)).get(0);
        assertThat(estado.get("pvMaximo").asInt()).isEqualTo(52);
        assertThat(estado.get("pvAtual").asInt()).isEqualTo(34);           // 44 − 10, o dano continua
        assertThat(estado.get("nomePersonagem").asString()).isEqualTo("Kael, o Bravo");
    }

    @Test
    void campoInexistenteOuDoTipoErradoDa400() throws Exception {
        var mestre = entrar("Mestre");
        UUID mesaId = criarMesa(mestre);

        var desconhecido = criarFicha(mestre, mesaId, "{\"nome\": \"X\", \"valoresBase\": {\"sanidade\": 50}}");
        var tipoErrado = criarFicha(mestre, mesaId, "{\"nome\": \"X\", \"valoresBase\": {\"forca\": \"forte\"}}");

        assertThat(desconhecido.statusCode()).isEqualTo(400);
        assertThat(desconhecido.body()).contains("sanidade");
        assertThat(tipoErrado.statusCode()).isEqualTo(400);
        assertThat(corpo(tipoErrado).get("campos").has("forca")).isTrue();
        assertThat(corpo(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/fichas", null))).isEmpty();
    }

    @Test
    void valorForaDoLimiteNaoBloqueia() throws Exception {
        var mestre = entrar("Mestre");
        UUID mesaId = criarMesa(mestre);

        var resposta = criarFicha(mestre, mesaId, "{\"nome\": \"Deus\", \"valoresBase\": {\"forca\": 40}}");

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThat(corpo(resposta).get("calculados").get("mod_forca").asInt()).isEqualTo(15);
    }

    @Test
    void npcDoMestreFicaEscondidoDosJogadores() throws Exception {
        var mestre = entrar("Mestre");
        var jogador = entrar("Jogador");
        UUID mesaId = criarMesa(mestre);
        adicionarJogador(mesaId, jogador);
        String npc = corpo(criarFicha(mestre, mesaId, "{\"nome\": \"Lich\"}")).get("id").asString();
        criarFicha(jogador, mesaId, "{\"nome\": \"Herói\"}");

        assertThat(corpo(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/fichas", null))).hasSize(2);
        assertThat(corpo(enviar(jogador, "GET", "/api/mesas/" + mesaId + "/fichas", null)))
                .singleElement().satisfies(ficha -> assertThat(ficha.get("nome").asString()).isEqualTo("Herói"));
        assertThat(enviar(jogador, "GET", "/api/mesas/" + mesaId + "/fichas/" + npc, null).statusCode()).isEqualTo(404);
    }

    @Test
    void permissoesDeCriacaoEEdicao() throws Exception {
        var mestre = entrar("Mestre");
        var jogadorA = entrar("Jogador A");
        var jogadorB = entrar("Jogador B");
        var estranho = entrar("Estranho");
        UUID mesaId = criarMesa(mestre);
        adicionarJogador(mesaId, jogadorA);
        adicionarJogador(mesaId, jogadorB);

        // Jogador não cria ficha em nome de outro.
        assertThat(criarFicha(jogadorA, mesaId, "{\"nome\": \"X\", \"donoId\": \"" + jogadorB.usuarioId() + "\"}")
                .statusCode()).isEqualTo(403);
        // Mestre cria ficha para um jogador, mas não para quem está fora da mesa.
        var paraB = criarFicha(mestre, mesaId, "{\"nome\": \"Ficha do B\", \"donoId\": \"" + jogadorB.usuarioId() + "\"}");
        assertThat(paraB.statusCode()).isEqualTo(201);
        assertThat(criarFicha(mestre, mesaId, "{\"nome\": \"X\", \"donoId\": \"" + estranho.usuarioId() + "\"}")
                .statusCode()).isEqualTo(400);

        String fichaB = corpo(paraB).get("id").asString();
        String edicao = "{\"nome\": \"Novo nome\", \"valoresBase\": {}}";
        assertThat(enviar(jogadorA, "PUT", "/api/mesas/" + mesaId + "/fichas/" + fichaB, edicao).statusCode()).isEqualTo(403);
        assertThat(enviar(jogadorB, "PUT", "/api/mesas/" + mesaId + "/fichas/" + fichaB, edicao).statusCode()).isEqualTo(200);
        assertThat(enviar(mestre, "PUT", "/api/mesas/" + mesaId + "/fichas/" + fichaB, edicao).statusCode()).isEqualTo(200);

        // Quem não participa nem descobre que a mesa existe.
        assertThat(enviar(estranho, "GET", "/api/mesas/" + mesaId + "/fichas", null).statusCode()).isEqualTo(404);
        assertThat(criarFicha(estranho, mesaId, "{\"nome\": \"X\"}").statusCode()).isEqualTo(404);
    }

    @Test
    void fichaDeOutraMesaNaoEAcessivelPelaMesaErrada() throws Exception {
        var mestre = entrar("Mestre");
        UUID mesa1 = criarMesa(mestre);
        UUID mesa2 = criarMesa(mestre);
        String ficha = corpo(criarFicha(mestre, mesa1, "{\"nome\": \"X\"}")).get("id").asString();

        assertThat(enviar(mestre, "GET", "/api/mesas/" + mesa2 + "/fichas/" + ficha, null).statusCode()).isEqualTo(404);
    }

    @Test
    void preVisualizarCalculaSemSalvar() throws Exception {
        var mestre = entrar("Mestre");
        UUID mesaId = criarMesa(mestre);

        var resposta = enviar(mestre, "POST", "/api/mesas/" + mesaId + "/fichas/pre-visualizar",
                "{\"valoresBase\": " + GUERREIRO + "}");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(corpo(resposta).get("atletismo").asInt()).isEqualTo(6);
        assertThat(corpo(resposta).get("pv_max").asInt()).isEqualTo(44);
        assertThat(corpo(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/fichas", null))).isEmpty();
        assertThat(enviar(mestre, "POST", "/api/mesas/" + mesaId + "/fichas/pre-visualizar",
                "{\"valoresBase\": {\"forca\": \"forte\"}}").statusCode()).isEqualTo(400);
    }

    @Test
    void definicaoDoSistemaParaMontarATela() throws Exception {
        var jogador = entrar("Jogador");

        var lista = corpo(enviar(jogador, "GET", "/api/sistemas", null));
        var dnd = corpo(enviar(jogador, "GET", "/api/sistemas/dnd5e", null));

        assertThat(lista.toString()).contains("\"id\":\"dnd5e\"");
        assertThat(dnd.get("grupos").size()).isEqualTo(5);
        assertThat(dnd.get("campos").get(0).get("chave").asString()).isEqualTo("nivel");
        assertThat(enviar(jogador, "GET", "/api/sistemas/nao-existe", null).statusCode()).isEqualTo(404);
    }

    /** Um PNG de 1x1 de verdade. */
    private static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==");

    private HttpResponse<String> enviarImagem(Sessao sessao, String caminho, String tipo, byte[] imagem) throws Exception {
        var pedido = HttpRequest.newBuilder(uri(caminho)).header("Content-Type", tipo)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(imagem)).build();
        return sessao.cliente().send(pedido, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void donoTrocaEARemoveAFotoEOEstadoAcompanha() throws Exception {
        var mestre = entrar("Mestre");
        var jogador = entrar("Jogador");
        var outro = entrar("Outro");
        UUID mesaId = criarMesa(mestre);
        adicionarJogador(mesaId, jogador);
        adicionarJogador(mesaId, outro);
        String fichaId = corpo(criarFicha(jogador, mesaId,
                "{\"nome\": \"Thordin\", \"valoresBase\": " + GUERREIRO + "}")).get("id").asString();
        String foto = "/api/mesas/" + mesaId + "/fichas/" + fichaId + "/foto";

        assertThat(enviarImagem(outro, foto, "image/png", PNG).statusCode()).isEqualTo(403);
        assertThat(enviarImagem(jogador, foto, "image/png", "nao sou imagem".getBytes()).statusCode()).isEqualTo(400);

        var enviada = enviarImagem(jogador, foto, "image/png", PNG);

        assertThat(enviada.statusCode()).isEqualTo(200);
        long versao = corpo(enviada).get("fotoVersao").asLong();
        assertThat(versao).isPositive();
        var baixada = outro.cliente().send(HttpRequest.newBuilder(uri(foto + "?v=" + versao)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(baixada.statusCode()).isEqualTo(200);
        assertThat(baixada.headers().firstValue("Content-Type")).hasValue("image/png");
        assertThat(baixada.body()).isEqualTo(PNG);
        assertThat(corpo(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/estados", null)).get(0)
                .get("fotoVersao").asLong()).isEqualTo(versao);

        var removida = enviar(mestre, "DELETE", foto, null);
        assertThat(removida.statusCode()).isEqualTo(200);
        assertThat(corpo(removida).get("fotoVersao").isNull()).isTrue();
        assertThat(enviar(jogador, "GET", foto, null).statusCode()).isEqualTo(404);
    }

    @Test
    void fichaCriadaDePersonagemProntoNasceComAFoto() throws Exception {
        var mestre = entrar("Mestre");
        String sistema = "prontos-" + UUID.randomUUID().toString().substring(0, 8);
        String definicao = """
                {"formato": 1, "id": "%s", "nome": "Com prontos", "versao": "1.0.0",
                 "campos": [{"chave": "forca", "rotulo": "Força", "tipo": "inteiro", "padrao": 10}],
                 "recursos": [{"chave": "pv", "rotulo": "PV", "maximo": "10"}],
                 "personagens": [{"chave": "rhiona", "nome": "Rhiona", "valoresBase": {"forca": 16},
                                  "foto": "data:image/png;base64,%s"}]}"""
                .formatted(sistema, java.util.Base64.getEncoder().encodeToString(PNG));
        assertThat(enviar(mestre, "POST", "/api/sistemas", definicao).statusCode()).isEqualTo(201);
        var mesa = enviar(mestre, "POST", "/api/mesas", "{\"nome\": \"Mesa\", \"sistema\": \"" + sistema + "\"}");
        UUID mesaId = UUID.fromString(corpo(mesa).get("id").asString());

        var criada = criarFicha(mestre, mesaId,
                "{\"nome\": \"Rhiona\", \"valoresBase\": {\"forca\": 16}, \"personagem\": \"rhiona\"}");
        var semPronto = criarFicha(mestre, mesaId,
                "{\"nome\": \"X\", \"valoresBase\": {}, \"personagem\": \"nao_existe\"}");

        assertThat(criada.statusCode()).isEqualTo(201);
        assertThat(corpo(criada).get("fotoVersao").isNull()).isFalse();
        assertThat(semPronto.statusCode()).isEqualTo(400);
        assertThat(corpo(enviar(mestre, "GET", "/api/sistemas/" + sistema, null)).get("personagens").get(0)
                .get("nome").asString()).isEqualTo("Rhiona");
    }

    private String ficha(String nome) {
        return "{\"nome\": \"" + nome + "\", \"valoresBase\": " + GUERREIRO + "}";
    }

    @Test
    void mestreExcluiQualquerFichaEJogadorSoAPropria() throws Exception {
        var mestre = entrar("Mestre");
        var jogador = entrar("Jogador");
        var outro = entrar("Outro");
        UUID mesaId = criarMesa(mestre);
        adicionarJogador(mesaId, jogador);
        adicionarJogador(mesaId, outro);
        String base = "/api/mesas/" + mesaId + "/fichas/";
        String doJogador = corpo(criarFicha(jogador, mesaId, ficha("Thordin"))).get("id").asString();
        String doOutro = corpo(criarFicha(outro, mesaId, ficha("Liriel"))).get("id").asString();
        String npc = corpo(criarFicha(mestre, mesaId, ficha("Goblin"))).get("id").asString();

        // Ficha alheia: 403 (outro jogador) ou 404 (NPC, que o jogador nem vê).
        assertThat(enviar(jogador, "DELETE", base + doOutro, null).statusCode()).isEqualTo(403);
        assertThat(enviar(jogador, "DELETE", base + npc, null).statusCode()).isEqualTo(404);
        assertThat(enviar(jogador, "DELETE", base + doJogador, null).statusCode()).isEqualTo(204);
        assertThat(enviar(mestre, "DELETE", base + doOutro, null).statusCode()).isEqualTo(204);

        assertThat(enviar(mestre, "GET", base + doJogador, null).statusCode()).isEqualTo(404);
        assertThat(corpo(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/estados", null)))
                .extracting(e -> e.get("fichaId").asString()).containsExactly(npc);
    }

    @Test
    void excluirTiraOCombatenteDoEncontroEMantemAsRolagens() throws Exception {
        var mestre = entrar("Mestre");
        UUID mesaId = criarMesa(mestre);
        String fichaId = corpo(criarFicha(mestre, mesaId, ficha("Goblin"))).get("id").asString();
        String encontro = "/api/mesas/" + mesaId + "/encontro";
        assertThat(enviar(mestre, "POST", encontro, "{\"nome\": \"Emboscada\"}").statusCode()).isEqualTo(201);
        assertThat(enviar(mestre, "POST", encontro + "/combatentes",
                "{\"fichaId\": \"" + fichaId + "\", \"iniciativa\": 12}").statusCode()).isEqualTo(201);
        assertThat(enviar(mestre, "POST", encontro + "/combatentes",
                "{\"nome\": \"Lobo\", \"iniciativa\": 7}").statusCode()).isEqualTo(201);
        assertThat(enviar(mestre, "POST", "/api/mesas/" + mesaId + "/rolagens/campo",
                "{\"fichaId\": \"" + fichaId + "\", \"chave\": \"atletismo\"}").statusCode()).isEqualTo(201);

        assertThat(enviar(mestre, "DELETE", "/api/mesas/" + mesaId + "/fichas/" + fichaId, null).statusCode())
                .isEqualTo(204);

        JsonNode combatentes = corpo(enviar(mestre, "GET", encontro, null)).get("encontro").get("combatentes");
        assertThat(combatentes).extracting(c -> c.get("nome").asString()).containsExactly("Lobo");
        assertThat(corpo(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/rolagens", null))).hasSize(1);
    }

    @Test
    void soOMestreTrocaODonoParaUmParticipanteOuNpc() throws Exception {
        var mestre = entrar("Mestre");
        var jogador = entrar("Jogador");
        var estranho = entrar("Estranho");
        UUID mesaId = criarMesa(mestre);
        adicionarJogador(mesaId, jogador);
        String base = "/api/mesas/" + mesaId + "/fichas/";
        String npc = corpo(criarFicha(mestre, mesaId, ficha("Thordin"))).get("id").asString();

        assertThat(enviar(jogador, "PUT", base + npc + "/dono",
                "{\"donoId\": \"" + jogador.usuarioId() + "\"}").statusCode()).isIn(403, 404);
        assertThat(enviar(mestre, "PUT", base + npc + "/dono",
                "{\"donoId\": \"" + estranho.usuarioId() + "\"}").statusCode()).isEqualTo(400);

        var paraJogador = enviar(mestre, "PUT", base + npc + "/dono", "{\"donoId\": \"" + jogador.usuarioId() + "\"}");

        assertThat(paraJogador.statusCode()).isEqualTo(200);
        assertThat(corpo(paraJogador).get("donoId").asString()).isEqualTo(jogador.usuarioId().toString());
        // Agora o jogador vê e edita a ficha; o estado ao vivo acompanha o dono.
        assertThat(enviar(jogador, "GET", base + npc, null).statusCode()).isEqualTo(200);
        assertThat(corpo(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/estados", null)).get(0)
                .get("donoId").asString()).isEqualTo(jogador.usuarioId().toString());

        var paraNpc = enviar(mestre, "PUT", base + npc + "/dono", "{\"donoId\": null}");
        assertThat(paraNpc.statusCode()).isEqualTo(200);
        assertThat(corpo(paraNpc).get("donoId").isNull()).isTrue();
    }
}
