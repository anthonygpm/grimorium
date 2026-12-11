package io.github.anthonygpm.grimorium.rolagem;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Type;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import io.github.anthonygpm.grimorium.mesa.MesaRepository;
import io.github.anthonygpm.grimorium.mesa.Papel;
import io.github.anthonygpm.grimorium.mesa.Participacao;
import io.github.anthonygpm.grimorium.mesa.ParticipacaoRepository;
import io.github.anthonygpm.grimorium.realtime.PublicadorDaMesa;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Testes de integração das rolagens no servidor, histórico por mesa,
 * uso de FichaCalculada e isolamento estrito de rolagens secretas do mestre.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RolagemIntegrationTest {

    @Autowired
    private Environment environment;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private SimpUserRegistry registroUsuarios;

    @Autowired
    private MesaRepository mesas;

    @Autowired
    private ParticipacaoRepository participacoes;

    @Autowired
    private UsuarioRepository usuarios;

    private final List<StompSession> sessoesAbertas = new ArrayList<>();

    @AfterEach
    void encerrarSessoes() {
        for (StompSession sessao : sessoesAbertas) {
            if (sessao.isConnected()) {
                sessao.disconnect();
            }
        }
        sessoesAbertas.clear();
    }

    private String porta() {
        return environment.getProperty("local.server.port");
    }

    private URI uri(String caminho) {
        return URI.create("http://localhost:" + porta() + caminho);
    }

    private record SessaoHttp(HttpClient cliente, CookieManager cookies, UUID usuarioId) {

        String cabecalhoCookie() {
            return cookies.getCookieStore().getCookies().stream()
                    .map(HttpCookie::toString)
                    .collect(Collectors.joining("; "));
        }
    }

    private SessaoHttp cadastrarELogar(String nome) throws Exception {
        var cookies = new CookieManager();
        var cliente = HttpClient.newBuilder().cookieHandler(cookies).build();
        String email = "rolagem-" + UUID.randomUUID() + "@grimorium.dev";
        String body = """
                {"nomeExibicao": "%s", "email": "%s", "senha": "senha-segura"}""".formatted(nome, email);
        var resp = cliente.send(
                HttpRequest.newBuilder(uri("/api/auth/cadastro"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(resp.statusCode()).isEqualTo(201);
        UUID id = UUID.fromString(jsonMapper.readTree(resp.body()).get("id").asString());
        return new SessaoHttp(cliente, cookies, id);
    }

    private HttpResponse<String> get(SessaoHttp sessao, String caminho) throws Exception {
        return sessao.cliente().send(
                HttpRequest.newBuilder(uri(caminho)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(SessaoHttp sessao, String caminho, String json) throws Exception {
        return sessao.cliente().send(
                HttpRequest.newBuilder(uri(caminho))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private UUID criarMesa(SessaoHttp mestre, String nome) throws Exception {
        var resp = post(mestre, "/api/mesas", """
                {"nome": "%s", "sistema": "dnd5e"}""".formatted(nome));
        assertThat(resp.statusCode()).isEqualTo(201);
        return UUID.fromString(jsonMapper.readTree(resp.body()).get("id").asString());
    }

    private void adicionarJogador(UUID mesaId, UUID jogadorId) {
        participacoes.save(new Participacao(
                mesas.findById(mesaId).orElseThrow(),
                usuarios.findById(jogadorId).orElseThrow(),
                Papel.JOGADOR));
    }

    /** Guerreiro D&D 5e nível 5 (Atletismo +6, Percepção +4): os números da antiga calculadora falsa. */
    private static final String GUERREIRO_NIVEL_5 = """
            {"nivel": 5, "dado_de_vida": 10, "forca": 16, "destreza": 14, "constituicao": 15,
             "inteligencia": 10, "sabedoria": 12, "carisma": 8,
             "prof_atletismo": true, "prof_percepcao": true,
             "prof_salvaguarda_forca": true, "prof_salvaguarda_constituicao": true,
             "ca_armadura": 16, "limite_destreza_ca": 0, "bonus_escudo": 2}""";

    /** Cria uma ficha de guerreiro nível 5 pela API de fichas (#11); o estado ao vivo nasce junto. */
    private String criarEstado(SessaoHttp sessao, UUID mesaId, String nomePersonagem) throws Exception {
        var resp = post(sessao, "/api/mesas/" + mesaId + "/fichas", """
                {"nome": "%s", "valoresBase": %s}""".formatted(nomePersonagem, GUERREIRO_NIVEL_5));
        assertThat(resp.statusCode()).isEqualTo(201);
        return jsonMapper.readTree(resp.body()).get("id").asString();
    }

    private StompSession conectarStomp(SessaoHttp sessao) throws Exception {
        var headers = new WebSocketHttpHeaders();
        headers.add("Cookie", sessao.cabecalhoCookie());
        StompSession stomp = new WebSocketStompClient(new StandardWebSocketClient())
                .connectAsync("ws://localhost:" + porta() + "/ws", headers, new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS);
        sessoesAbertas.add(stomp);
        return stomp;
    }

    private void aguardarAssinaturas(String destino, int esperado) throws InterruptedException {
        long limite = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < limite) {
            if (registroUsuarios.findSubscriptions(s -> destino.equals(s.getDestination())).size() >= esperado) {
                return;
            }
            Thread.sleep(50);
        }
        assertThat(registroUsuarios.findSubscriptions(s -> destino.equals(s.getDestination())).size())
                .isGreaterThanOrEqualTo(esperado);
    }

    private static StompFrameHandler coletor(BlockingQueue<String> fila) {
        return new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                fila.add(new String((byte[]) payload, StandardCharsets.UTF_8));
            }
        };
    }

    @Test
    void rolarExpressaoGeraResultadoNoServidorEApareceNoHistorico() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        UUID mesaId = criarMesa(mestre, "Masmorra");

        var resp = post(mestre, "/api/mesas/" + mesaId + "/rolagens", """
                {"expressao": "2d6+4", "rotulo": "Espada longa"}""");
        assertThat(resp.statusCode()).isEqualTo(201);

        JsonNode rolagem = jsonMapper.readTree(resp.body());
        assertThat(rolagem.get("expressao").asString()).isEqualTo("2d6+4");
        assertThat(rolagem.get("origem").asString()).isEqualTo("SITE");
        assertThat(rolagem.get("modificador").asInt()).isEqualTo(4);

        JsonNode valores = rolagem.get("dadosRolados").get(0).get("valores");
        assertThat(valores).hasSize(2);
        int somaDados = valores.get(0).asInt() + valores.get(1).asInt();
        assertThat(valores.get(0).asInt()).isBetween(1, 6);
        assertThat(valores.get(1).asInt()).isBetween(1, 6);
        assertThat(rolagem.get("total").asInt()).isEqualTo(somaDados + 4);

        var listaResp = get(mestre, "/api/mesas/" + mesaId + "/rolagens");
        assertThat(listaResp.statusCode()).isEqualTo(200);
        JsonNode historico = jsonMapper.readTree(listaResp.body());
        assertThat(historico).hasSize(1);
        assertThat(historico.get(0).get("id").asString()).isEqualTo(rolagem.get("id").asString());
    }

    @Test
    void rolarCampoUsaFichaCalculadaEValidaPermissaoEChave() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogadorA = cadastrarELogar("Jogador A");
        SessaoHttp jogadorB = cadastrarELogar("Jogador B");
        SessaoHttp estranho = cadastrarELogar("Estranho");

        UUID mesaId = criarMesa(mestre, "Testes");
        adicionarJogador(mesaId, jogadorA.usuarioId());
        adicionarJogador(mesaId, jogadorB.usuarioId());

        String fichaA = criarEstado(jogadorA, mesaId, "Thorin");
        String fichaB = criarEstado(jogadorB, mesaId, "Legolas");
        String urlCampo = "/api/mesas/" + mesaId + "/rolagens/campo";

        // Guerreiro nível 5: atletismo = +6; com bonusExtra = 2 => modificador = +8
        var resp = post(jogadorA, urlCampo, """
                {"fichaId": "%s", "chave": "atletismo", "bonusExtra": 2}""".formatted(fichaA));
        assertThat(resp.statusCode()).isEqualTo(201);
        JsonNode rolagem = jsonMapper.readTree(resp.body());
        assertThat(rolagem.get("chaveCampo").asString()).isEqualTo("atletismo");
        assertThat(rolagem.get("modificador").asInt()).isEqualTo(8);
        assertThat(rolagem.get("expressao").asString()).isEqualTo("1d20+8");
        int d20 = rolagem.get("dadosRolados").get(0).get("escolhidos").get(0).asInt();
        assertThat(d20).isBetween(1, 20);
        assertThat(rolagem.get("total").asInt()).isEqualTo(d20 + 8);

        assertThat(post(jogadorA, urlCampo, """
                {"fichaId": "%s", "chave": "chave_inexistente"}""".formatted(fichaA)).statusCode())
                .isEqualTo(400);

        assertThat(post(jogadorA, urlCampo, """
                {"fichaId": "%s", "chave": "percepcao"}""".formatted(fichaB)).statusCode())
                .isEqualTo(403);

        assertThat(post(mestre, urlCampo, """
                {"fichaId": "%s", "chave": "percepcao"}""".formatted(fichaB)).statusCode())
                .isEqualTo(201);

        assertThat(get(estranho, "/api/mesas/" + mesaId + "/rolagens").statusCode()).isEqualTo(404);
    }

    @Test
    void vantagemEDesvantagemRolamDoisDados() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        UUID mesaId = criarMesa(mestre, "Vantagem");
        String url = "/api/mesas/" + mesaId + "/rolagens";

        JsonNode vant = jsonMapper.readTree(post(mestre, url, """
                {"expressao": "1d20+3", "modo": "VANTAGEM"}""").body());
        JsonNode grupoVant = vant.get("dadosRolados").get(0);
        int v1 = grupoVant.get("valores").get(0).asInt();
        int v2 = grupoVant.get("valores").get(1).asInt();
        assertThat(grupoVant.get("escolhidos").get(0).asInt()).isEqualTo(Math.max(v1, v2));
        assertThat(vant.get("total").asInt()).isEqualTo(Math.max(v1, v2) + 3);

        JsonNode desv = jsonMapper.readTree(post(mestre, url, """
                {"expressao": "1d20-1", "modo": "DESVANTAGEM"}""").body());
        JsonNode grupoDesv = desv.get("dadosRolados").get(0);
        int d1 = grupoDesv.get("valores").get(0).asInt();
        int d2 = grupoDesv.get("valores").get(1).asInt();
        assertThat(grupoDesv.get("escolhidos").get(0).asInt()).isEqualTo(Math.min(d1, d2));
        assertThat(desv.get("total").asInt()).isEqualTo(Math.min(d1, d2) - 1);

        assertThat(post(mestre, url, """
                {"expressao": "2d6", "modo": "VANTAGEM"}""").statusCode()).isEqualTo(400);
    }

    @Test
    void rolagemPublicaApareceEmTempoRealParaTodosDaMesa() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        UUID mesaId = criarMesa(mestre, "Ao Vivo");
        adicionarJogador(mesaId, jogador.usuarioId());

        String topico = PublicadorDaMesa.topicoDaMesa(mesaId);
        BlockingQueue<String> evMestre = new LinkedBlockingQueue<>();
        BlockingQueue<String> evJogador = new LinkedBlockingQueue<>();

        StompSession wsMestre = conectarStomp(mestre);
        StompSession wsJogador = conectarStomp(jogador);
        wsMestre.subscribe(topico, coletor(evMestre));
        wsJogador.subscribe(topico, coletor(evJogador));
        aguardarAssinaturas(topico, 2);

        var resp = post(jogador, "/api/mesas/" + mesaId + "/rolagens", """
                {"expressao": "2d6+3", "rotulo": "Bola de fogo"}""");
        assertThat(resp.statusCode()).isEqualTo(201);
        String id = jsonMapper.readTree(resp.body()).get("id").asString();

        JsonNode msgMestre = jsonMapper.readTree(evMestre.poll(3, TimeUnit.SECONDS));
        JsonNode msgJogador = jsonMapper.readTree(evJogador.poll(3, TimeUnit.SECONDS));
        assertThat(msgMestre.get("tipo").asString()).isEqualTo(PublicadorDeRolagem.EVENTO_NOVA_ROLAGEM);
        assertThat(msgMestre.get("dados").get("id").asString()).isEqualTo(id);
        assertThat(msgJogador.get("dados").get("id").asString()).isEqualTo(id);
    }

    @Test
    void rolagemSecretaDoMestreNuncaChegaAosJogadores() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        UUID mesaId = criarMesa(mestre, "Escudo do Mestre");
        adicionarJogador(mesaId, jogador.usuarioId());

        assertThat(post(jogador, "/api/mesas/" + mesaId + "/rolagens", """
                {"expressao": "1d20", "secreta": true}""").statusCode()).isEqualTo(403);

        String topico = PublicadorDaMesa.topicoDaMesa(mesaId);
        String filaUsuario = PublicadorDaMesa.destinoFilaUsuario(mesaId);

        BlockingQueue<String> topicoMestre = new LinkedBlockingQueue<>();
        BlockingQueue<String> filaMestre = new LinkedBlockingQueue<>();
        BlockingQueue<String> topicoJogador = new LinkedBlockingQueue<>();
        BlockingQueue<String> filaJogador = new LinkedBlockingQueue<>();

        StompSession wsMestre = conectarStomp(mestre);
        StompSession wsJogador = conectarStomp(jogador);
        wsMestre.subscribe(topico, coletor(topicoMestre));
        wsMestre.subscribe(filaUsuario, coletor(filaMestre));
        wsJogador.subscribe(topico, coletor(topicoJogador));
        wsJogador.subscribe(filaUsuario, coletor(filaJogador));

        aguardarAssinaturas(topico, 2);
        aguardarAssinaturas(filaUsuario, 2);

        var resp = post(mestre, "/api/mesas/" + mesaId + "/rolagens", """
                {"expressao": "1d20+4", "rotulo": "Furtividade do Dragão", "secreta": true}""");
        assertThat(resp.statusCode()).isEqualTo(201);
        String rolagemId = jsonMapper.readTree(resp.body()).get("id").asString();

        JsonNode secretaMestre = jsonMapper.readTree(filaMestre.poll(3, TimeUnit.SECONDS));
        assertThat(secretaMestre.get("tipo").asString()).isEqualTo(PublicadorDeRolagem.EVENTO_NOVA_ROLAGEM);
        assertThat(secretaMestre.get("dados").get("id").asString()).isEqualTo(rolagemId);
        assertThat(secretaMestre.get("dados").get("secreta").asBoolean()).isTrue();

        assertThat(topicoMestre.poll(300, TimeUnit.MILLISECONDS)).isNull();
        assertThat(topicoJogador.poll(300, TimeUnit.MILLISECONDS)).isNull();
        assertThat(filaJogador.poll(300, TimeUnit.MILLISECONDS)).isNull();

        JsonNode historicoMestre = jsonMapper.readTree(get(mestre, "/api/mesas/" + mesaId + "/rolagens").body());
        JsonNode historicoJogador = jsonMapper.readTree(get(jogador, "/api/mesas/" + mesaId + "/rolagens").body());
        assertThat(historicoMestre).hasSize(1);
        assertThat(historicoJogador).isEmpty();
    }

    @Test
    void rolarCampoComFichaInexistenteOuDeOutraMesaDa404ENaoGravaHistorico() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        UUID mesaId = criarMesa(mestre, "Mesa A");
        UUID outraMesaId = criarMesa(mestre, "Mesa B");
        adicionarJogador(mesaId, jogador.usuarioId());

        String fichaOutraMesa = criarEstado(mestre, outraMesaId, "Ficha Estrangeira");
        String urlCampo = "/api/mesas/" + mesaId + "/rolagens/campo";

        assertThat(post(jogador, urlCampo, """
                {"fichaId": "%s", "chave": "atletismo"}""".formatted(UUID.randomUUID())).statusCode())
                .isEqualTo(404);
        assertThat(post(jogador, urlCampo, """
                {"fichaId": "%s", "chave": "atletismo"}""".formatted(fichaOutraMesa)).statusCode())
                .isEqualTo(404);

        JsonNode historico = jsonMapper.readTree(get(mestre, "/api/mesas/" + mesaId + "/rolagens").body());
        assertThat(historico).isEmpty();
    }
}
