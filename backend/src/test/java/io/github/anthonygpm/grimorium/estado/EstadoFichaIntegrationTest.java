package io.github.anthonygpm.grimorium.estado;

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
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
 * Testes de integração do estado ao vivo de ficha: máximos vindos de FichaCalculada,
 * dano/cura/PV temporário, recursos gastos, permissões e broadcast em tempo real.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EstadoFichaIntegrationTest {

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
        String email = "estado-" + UUID.randomUUID() + "@grimorium.dev";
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

    private HttpResponse<String> put(SessaoHttp sessao, String caminho, String json) throws Exception {
        return sessao.cliente().send(
                HttpRequest.newBuilder(uri(caminho))
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString(json))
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

    /** Guerreiro D&D 5e nível 5: 44 PV e 5 dados de vida (os números da antiga calculadora falsa). */
    private static final String GUERREIRO_NIVEL_5 = """
            {"nivel": 5, "dado_de_vida": 10, "forca": 16, "destreza": 14, "constituicao": 15,
             "inteligencia": 10, "sabedoria": 12, "carisma": 8,
             "prof_atletismo": true, "prof_percepcao": true,
             "prof_salvaguarda_forca": true, "prof_salvaguarda_constituicao": true,
             "ca_armadura": 16, "limite_destreza_ca": 0, "bonus_escudo": 2}""";

    /**
     * Cria uma ficha de guerreiro nível 5 pela API de fichas (#11) e devolve o estado ao vivo,
     * que nasce junto com ela.
     */
    private JsonNode criarEstado(SessaoHttp sessao, UUID mesaId, String nomePersonagem, UUID donoId) throws Exception {
        String dono = donoId == null ? "" : ", \"donoId\": \"%s\"".formatted(donoId);
        var resp = post(sessao, "/api/mesas/" + mesaId + "/fichas", """
                {"nome": "%s"%s, "valoresBase": %s}""".formatted(nomePersonagem, dono, GUERREIRO_NIVEL_5));
        assertThat(resp.statusCode()).isEqualTo(201);
        String fichaId = jsonMapper.readTree(resp.body()).get("id").asString();

        JsonNode estados = jsonMapper.readTree(get(sessao, "/api/mesas/" + mesaId + "/estados").body());
        for (JsonNode estado : estados) {
            if (estado.get("fichaId").asString().equals(fichaId)) {
                return estado;
            }
        }
        throw new AssertionError("A ficha " + fichaId + " foi criada sem estado ao vivo.");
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
    void criarEstadoUsaMaximosDaFichaCalculada() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        UUID mesaId = criarMesa(mestre, "Campanha");

        JsonNode criado = criarEstado(mestre, mesaId, "Thordin", null);

        // Guerreiro nível 5: pv_max = 44, dados_de_vida_max = 5
        assertThat(criado.get("pvAtual").asInt()).isEqualTo(44);
        assertThat(criado.get("pvMaximo").asInt()).isEqualTo(44);
        assertThat(criado.get("pvTemporario").asInt()).isEqualTo(0);
        assertThat(criado.get("recursos")).singleElement().satisfies(recurso -> {
            assertThat(recurso.get("chave").asString()).isEqualTo("dados_de_vida");
            assertThat(recurso.get("gasto").asInt()).isEqualTo(0);
            assertThat(recurso.get("disponivel").asInt()).isEqualTo(5);
            assertThat(recurso.get("maximo").asInt()).isEqualTo(5);
        });

        JsonNode lista = jsonMapper.readTree(get(mestre, "/api/mesas/" + mesaId + "/estados").body());
        assertThat(lista).hasSize(1);
    }

    @Test
    void atalhoPostEstadosCriaUmaFichaDeVerdadeComValoresPadrao() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        UUID mesaId = criarMesa(mestre, "Atalho");

        var resp = post(mestre, "/api/mesas/" + mesaId + "/estados", """
                {"nomePersonagem": "Goblin", "fichaId": "%s"}""".formatted(UUID.randomUUID()));

        assertThat(resp.statusCode()).isEqualTo(201);
        JsonNode estado = jsonMapper.readTree(resp.body());
        // D&D 5e com valores padrão: d8 + mod CON 0 = 8 PV.
        assertThat(estado.get("pvMaximo").asInt()).isEqualTo(8);
        // O fichaId enviado pelo cliente é ignorado: a ficha é criada pelo servidor e existe em /fichas.
        String fichaId = estado.get("fichaId").asString();
        assertThat(get(mestre, "/api/mesas/" + mesaId + "/fichas/" + fichaId).statusCode()).isEqualTo(200);
    }

    @Test
    void danoAbsorvePvTemporarioAntesDoPvAtualECuraRespeitaMaximo() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        UUID mesaId = criarMesa(mestre, "Combate");
        String fichaId = criarEstado(mestre, mesaId, "Kael", null).get("fichaId").asString();
        String base = "/api/mesas/" + mesaId + "/estados/" + fichaId;

        var tempResp = put(mestre, base + "/pv-temporario", "{\"valor\": 10}");
        assertThat(tempResp.statusCode()).isEqualTo(200);
        assertThat(jsonMapper.readTree(tempResp.body()).get("pvTemporario").asInt()).isEqualTo(10);

        var danoResp = post(mestre, base + "/dano", "{\"valor\": 15}");
        assertThat(danoResp.statusCode()).isEqualTo(200);
        JsonNode posDano = jsonMapper.readTree(danoResp.body());
        assertThat(posDano.get("pvTemporario").asInt()).isEqualTo(0);
        assertThat(posDano.get("pvAtual").asInt()).isEqualTo(39);

        var curaResp = post(mestre, base + "/cura", "{\"valor\": 20}");
        assertThat(curaResp.statusCode()).isEqualTo(200);
        assertThat(jsonMapper.readTree(curaResp.body()).get("pvAtual").asInt()).isEqualTo(44);

        var danoLetalResp = post(mestre, base + "/dano", "{\"valor\": 999}");
        assertThat(danoLetalResp.statusCode()).isEqualTo(200);
        assertThat(jsonMapper.readTree(danoLetalResp.body()).get("pvAtual").asInt()).isEqualTo(0);
    }

    @Test
    void alterarRecursosValidaChaveELimite() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        UUID mesaId = criarMesa(mestre, "Recursos");
        String fichaId = criarEstado(mestre, mesaId, "Lyra", null).get("fichaId").asString();
        String base = "/api/mesas/" + mesaId + "/estados/" + fichaId + "/recursos";

        var ok = put(mestre, base + "/dados_de_vida", "{\"gasto\": 2}");
        assertThat(ok.statusCode()).isEqualTo(200);
        JsonNode recurso = jsonMapper.readTree(ok.body()).get("recursos").get(0);
        assertThat(recurso.get("gasto").asInt()).isEqualTo(2);
        assertThat(recurso.get("disponivel").asInt()).isEqualTo(3);

        assertThat(put(mestre, base + "/dados_de_vida", "{\"gasto\": 6}").statusCode()).isEqualTo(400);
        assertThat(put(mestre, base + "/recurso_inexistente", "{\"gasto\": 1}").statusCode()).isEqualTo(400);
    }

    @Test
    void jogadorSoAlteraPropriaFichaEMestreAlteraQualquerUma() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogadorA = cadastrarELogar("Jogador A");
        SessaoHttp jogadorB = cadastrarELogar("Jogador B");
        SessaoHttp estranho = cadastrarELogar("Estranho");

        UUID mesaId = criarMesa(mestre, "Permissões");
        adicionarJogador(mesaId, jogadorA.usuarioId());
        adicionarJogador(mesaId, jogadorB.usuarioId());

        String fichaA = criarEstado(jogadorA, mesaId, "Personagem A", null).get("fichaId").asString();
        String fichaB = criarEstado(jogadorB, mesaId, "Personagem B", null).get("fichaId").asString();
        String fichaNpc = criarEstado(mestre, mesaId, "Goblin Chefe", null).get("fichaId").asString();

        assertThat(post(jogadorA, "/api/mesas/" + mesaId + "/estados/" + fichaA + "/dano", "{\"valor\": 3}")
                .statusCode()).isEqualTo(200);
        assertThat(post(jogadorA, "/api/mesas/" + mesaId + "/estados/" + fichaB + "/dano", "{\"valor\": 3}")
                .statusCode()).isEqualTo(403);
        assertThat(post(jogadorA, "/api/mesas/" + mesaId + "/estados/" + fichaNpc + "/dano", "{\"valor\": 3}")
                .statusCode()).isEqualTo(403);

        assertThat(post(mestre, "/api/mesas/" + mesaId + "/estados/" + fichaA + "/cura", "{\"valor\": 1}")
                .statusCode()).isEqualTo(200);
        assertThat(post(mestre, "/api/mesas/" + mesaId + "/estados/" + fichaB + "/dano", "{\"valor\": 5}")
                .statusCode()).isEqualTo(200);
        assertThat(post(mestre, "/api/mesas/" + mesaId + "/estados/" + fichaNpc + "/dano", "{\"valor\": 7}")
                .statusCode()).isEqualTo(200);

        assertThat(get(estranho, "/api/mesas/" + mesaId + "/estados").statusCode()).isEqualTo(404);
    }

    @Test
    void mudancaDePvERecursosApareceEmTempoRealParaTodosDaMesa() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        UUID mesaId = criarMesa(mestre, "Tempo Real");
        adicionarJogador(mesaId, jogador.usuarioId());

        String fichaId = criarEstado(jogador, mesaId, "Elowen", null).get("fichaId").asString();

        String topico = PublicadorDaMesa.topicoDaMesa(mesaId);
        BlockingQueue<String> eventosMestre = new LinkedBlockingQueue<>();
        BlockingQueue<String> eventosJogador = new LinkedBlockingQueue<>();

        StompSession wsMestre = conectarStomp(mestre);
        StompSession wsJogador = conectarStomp(jogador);
        wsMestre.subscribe(topico, coletor(eventosMestre));
        wsJogador.subscribe(topico, coletor(eventosJogador));
        aguardarAssinaturas(topico, 2);

        assertThat(post(jogador, "/api/mesas/" + mesaId + "/estados/" + fichaId + "/dano", "{\"valor\": 9}")
                .statusCode()).isEqualTo(200);

        JsonNode evMestre = jsonMapper.readTree(eventosMestre.poll(3, TimeUnit.SECONDS));
        JsonNode evJogador = jsonMapper.readTree(eventosJogador.poll(3, TimeUnit.SECONDS));
        assertThat(evMestre.get("tipo").asString()).isEqualTo(EstadoFichaService.EVENTO_ATUALIZADO);
        assertThat(evMestre.get("dados").get("pvAtual").asInt()).isEqualTo(35);
        assertThat(evJogador.get("dados").get("pvAtual").asInt()).isEqualTo(35);

        assertThat(put(mestre, "/api/mesas/" + mesaId + "/estados/" + fichaId + "/recursos/dados_de_vida",
                "{\"gasto\": 1}").statusCode()).isEqualTo(200);

        JsonNode evRecursoJogador = jsonMapper.readTree(eventosJogador.poll(3, TimeUnit.SECONDS));
        assertThat(evRecursoJogador.get("dados").get("recursos").get(0).get("disponivel").asInt()).isEqualTo(4);
    }

    @Test
    void danoSimultaneoNaoPerdeAtualizacao() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        UUID mesaId = criarMesa(mestre, "Concorrência");
        adicionarJogador(mesaId, jogador.usuarioId());

        String fichaId = criarEstado(jogador, mesaId, "Bárbaro", null).get("fichaId").asString();
        String caminhoDano = "/api/mesas/" + mesaId + "/estados/" + fichaId + "/dano";

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int rodada = 0; rodada < 5; rodada++) {
                var barreira = new CyclicBarrier(2);
                Future<Integer> r1 = pool.submit(() -> {
                    barreira.await(5, TimeUnit.SECONDS);
                    return post(mestre, caminhoDano, "{\"valor\": 3}").statusCode();
                });
                Future<Integer> r2 = pool.submit(() -> {
                    barreira.await(5, TimeUnit.SECONDS);
                    return post(jogador, caminhoDano, "{\"valor\": 3}").statusCode();
                });
                assertThat(r1.get(10, TimeUnit.SECONDS)).isEqualTo(200);
                assertThat(r2.get(10, TimeUnit.SECONDS)).isEqualTo(200);
            }
        } finally {
            pool.shutdownNow();
        }

        JsonNode estadoFinal = jsonMapper.readTree(get(mestre, "/api/mesas/" + mesaId + "/estados").body()).get(0);
        // Começou com 44 PV; 5 rodadas × 2 threads × 3 de dano = 30 de dano total.
        assertThat(estadoFinal.get("pvAtual").asInt()).isEqualTo(14);
    }

    @Test
    void valorAcimaDoLimiteDa400SemEstourarInteiro() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        UUID mesaId = criarMesa(mestre, "Limites");
        String fichaId = criarEstado(mestre, mesaId, "Paladino", null).get("fichaId").asString();
        String base = "/api/mesas/" + mesaId + "/estados/" + fichaId;

        assertThat(post(mestre, base + "/cura", "{\"valor\": 2147483647}").statusCode()).isEqualTo(400);
        assertThat(post(mestre, base + "/dano", "{\"valor\": 10001}").statusCode()).isEqualTo(400);
        assertThat(put(mestre, base + "/pv-temporario", "{\"valor\": 10001}").statusCode()).isEqualTo(400);
    }
}
