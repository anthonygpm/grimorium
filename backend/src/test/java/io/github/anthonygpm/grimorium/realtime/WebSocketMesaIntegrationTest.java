package io.github.anthonygpm.grimorium.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.messaging.simp.stomp.StompCommand;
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
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Testes de integração do WebSocket STOMP por mesa: autenticação via sessão HTTP,
 * entrega em múltiplas abas e bloqueio de assinatura para não participantes.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebSocketMesaIntegrationTest {

    @Autowired
    private Environment environment;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private PublicadorDaMesa publicador;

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

    private URI httpUri(String caminho) {
        return URI.create("http://localhost:" + porta() + caminho);
    }

    private String wsUrl() {
        return "ws://localhost:" + porta() + "/ws";
    }

    private WebSocketStompClient novoClienteStomp() {
        return new WebSocketStompClient(new StandardWebSocketClient());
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
        String email = "ws-" + UUID.randomUUID() + "@grimorium.dev";
        String body = """
                {"nomeExibicao": "%s", "email": "%s", "senha": "senha-segura"}""".formatted(nome, email);
        var req = HttpRequest.newBuilder(httpUri("/api/auth/cadastro"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        var resp = cliente.send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(resp.statusCode()).isEqualTo(201);
        UUID id = UUID.fromString(jsonMapper.readTree(resp.body()).get("id").asString());
        return new SessaoHttp(cliente, cookies, id);
    }

    private UUID criarMesa(SessaoHttp sessao, String nome) throws Exception {
        var req = HttpRequest.newBuilder(httpUri("/api/mesas"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"nome": "%s", "sistema": "dnd5e"}""".formatted(nome)))
                .build();
        var resp = sessao.cliente().send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(resp.statusCode()).isEqualTo(201);
        return UUID.fromString(jsonMapper.readTree(resp.body()).get("id").asString());
    }

    private StompSession conectar(SessaoHttp sessao, CompletableFuture<Throwable> erroFuture) throws Exception {
        var headers = new WebSocketHttpHeaders();
        headers.add("Cookie", sessao.cabecalhoCookie());

        var handler = new StompSessionHandlerAdapter() {
            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                erroFuture.complete(new IllegalStateException(headers.getFirst("message")));
            }

            @Override
            public void handleException(StompSession session, StompCommand command, StompHeaders headers,
                                        byte[] payload, Throwable exception) {
                erroFuture.complete(exception);
            }

            @Override
            public void handleTransportError(StompSession session, Throwable exception) {
                erroFuture.complete(exception);
            }
        };

        StompSession stomp = novoClienteStomp()
                .connectAsync(wsUrl(), headers, handler)
                .get(5, TimeUnit.SECONDS);
        sessoesAbertas.add(stomp);
        return stomp;
    }

    private void aguardarAssinaturas(String destino, int esperado) throws InterruptedException {
        long limite = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < limite) {
            int atual = registroUsuarios.findSubscriptions(s -> destino.equals(s.getDestination())).size();
            if (atual >= esperado) {
                return;
            }
            Thread.sleep(50);
        }
        int atual = registroUsuarios.findSubscriptions(s -> destino.equals(s.getDestination())).size();
        assertThat(atual).as("assinaturas em " + destino).isGreaterThanOrEqualTo(esperado);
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
    void conexaoSemSessaoERecusada() {
        var cliente = novoClienteStomp();
        assertThatThrownBy(() -> cliente.connectAsync(wsUrl(), new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class);
    }

    @Test
    void duasAbasRecebemOMesmoEvento() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        UUID mesaId = criarMesa(mestre, "Mesa Ao Vivo");
        participacoes.save(new Participacao(
                mesas.findById(mesaId).orElseThrow(),
                usuarios.findById(jogador.usuarioId()).orElseThrow(),
                Papel.JOGADOR));

        String topico = PublicadorDaMesa.topicoDaMesa(mesaId);
        BlockingQueue<String> abaMestre1 = new LinkedBlockingQueue<>();
        BlockingQueue<String> abaMestre2 = new LinkedBlockingQueue<>();
        BlockingQueue<String> abaJogador = new LinkedBlockingQueue<>();

        StompSession sessao1 = conectar(mestre, new CompletableFuture<>());
        StompSession sessao2 = conectar(mestre, new CompletableFuture<>());
        StompSession sessaoJogador = conectar(jogador, new CompletableFuture<>());

        sessao1.subscribe(topico, coletor(abaMestre1));
        sessao2.subscribe(topico, coletor(abaMestre2));
        sessaoJogador.subscribe(topico, coletor(abaJogador));

        aguardarAssinaturas(topico, 3);

        publicador.publicar(mesaId, "TESTE", Map.of("valor", 42));

        String msg1 = abaMestre1.poll(3, TimeUnit.SECONDS);
        String msg2 = abaMestre2.poll(3, TimeUnit.SECONDS);
        String msg3 = abaJogador.poll(3, TimeUnit.SECONDS);

        assertThat(msg1).isNotNull();
        assertThat(msg2).isNotNull();
        assertThat(msg3).isNotNull();

        JsonNode evento = jsonMapper.readTree(msg1);
        assertThat(evento.get("tipo").asString()).isEqualTo("TESTE");
        assertThat(evento.get("mesaId").asString()).isEqualTo(mesaId.toString());
        assertThat(evento.get("dados").get("valor").asInt()).isEqualTo(42);
        assertThat(msg2).isEqualTo(msg1);
        assertThat(msg3).isEqualTo(msg1);
    }

    @Test
    void naoParticipanteNaoRecebeEventosDaMesa() throws Exception {
        SessaoHttp alice = cadastrarELogar("Alice");
        SessaoHttp bob = cadastrarELogar("Bob");
        UUID mesaAlice = criarMesa(alice, "Mesa Privada");
        String topico = PublicadorDaMesa.topicoDaMesa(mesaAlice);

        BlockingQueue<String> mensagensAlice = new LinkedBlockingQueue<>();
        BlockingQueue<String> mensagensBob = new LinkedBlockingQueue<>();
        CompletableFuture<Throwable> erroBob = new CompletableFuture<>();

        StompSession sessaoAlice = conectar(alice, new CompletableFuture<>());
        sessaoAlice.subscribe(topico, coletor(mensagensAlice));
        aguardarAssinaturas(topico, 1);

        StompSession sessaoBob = conectar(bob, erroBob);
        sessaoBob.subscribe(topico, coletor(mensagensBob));

        assertThat(erroBob.get(3, TimeUnit.SECONDS)).isNotNull();
        assertThat(registroUsuarios.findSubscriptions(s -> topico.equals(s.getDestination()))).hasSize(1);

        publicador.publicar(mesaAlice, "SEGREDO", Map.of("ok", true));

        assertThat(mensagensAlice.poll(3, TimeUnit.SECONDS)).contains("SEGREDO");
        assertThat(mensagensBob.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void destinoDesconhecidoERecusado() throws Exception {
        SessaoHttp usuario = cadastrarELogar("Curioso");
        CompletableFuture<Throwable> erro = new CompletableFuture<>();

        StompSession sessao = conectar(usuario, erro);
        sessao.subscribe("/topic/outra-coisa", coletor(new LinkedBlockingQueue<>()));

        assertThat(erro.get(3, TimeUnit.SECONDS)).isNotNull();
        assertThat(registroUsuarios.findSubscriptions(s -> "/topic/outra-coisa".equals(s.getDestination())))
                .isEmpty();
    }

    @Test
    void clienteNaoPodePublicarDiretoNoTopicoDaMesa() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        UUID mesaId = criarMesa(mestre, "Mesa Protegida");
        participacoes.save(new Participacao(
                mesas.findById(mesaId).orElseThrow(),
                usuarios.findById(jogador.usuarioId()).orElseThrow(),
                Papel.JOGADOR));

        String topico = PublicadorDaMesa.topicoDaMesa(mesaId);
        BlockingQueue<String> mensagensMestre = new LinkedBlockingQueue<>();
        StompSession sessaoMestre = conectar(mestre, new CompletableFuture<>());
        sessaoMestre.subscribe(topico, coletor(mensagensMestre));
        aguardarAssinaturas(topico, 1);

        CompletableFuture<Throwable> erroJogador = new CompletableFuture<>();
        StompSession sessaoJogador = conectar(jogador, erroJogador);
        sessaoJogador.send(topico, "{\"tipo\":\"FORJADO\"}".getBytes(StandardCharsets.UTF_8));

        assertThat(erroJogador.get(3, TimeUnit.SECONDS)).isNotNull();
        assertThat(mensagensMestre.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void jogadorRemovidoRecebeAvisoEDeixaDeReceberEventosDaMesa() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        UUID mesaId = criarMesa(mestre, "Mesa com Remoção");
        participacoes.save(new Participacao(
                mesas.findById(mesaId).orElseThrow(),
                usuarios.findById(jogador.usuarioId()).orElseThrow(),
                Papel.JOGADOR));

        String topico = PublicadorDaMesa.topicoDaMesa(mesaId);
        String filaUsuario = PublicadorDaMesa.destinoFilaUsuario(mesaId);

        BlockingQueue<String> eventosMestre = new LinkedBlockingQueue<>();
        BlockingQueue<String> eventosJogadorTopico = new LinkedBlockingQueue<>();
        BlockingQueue<String> eventosJogadorFila = new LinkedBlockingQueue<>();
        CompletableFuture<Throwable> erroJogador = new CompletableFuture<>();

        StompSession sessaoMestre = conectar(mestre, new CompletableFuture<>());
        StompSession sessaoJogador = conectar(jogador, erroJogador);
        sessaoMestre.subscribe(topico, coletor(eventosMestre));
        sessaoJogador.subscribe(topico, coletor(eventosJogadorTopico));
        sessaoJogador.subscribe(filaUsuario, coletor(eventosJogadorFila));

        aguardarAssinaturas(topico, 2);
        aguardarAssinaturas(filaUsuario, 1);

        var remocao = mestre.cliente().send(
                HttpRequest.newBuilder(httpUri("/api/mesas/" + mesaId + "/participantes/" + jogador.usuarioId()))
                        .DELETE()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(remocao.statusCode()).isEqualTo(204);

        String aviso = eventosJogadorFila.poll(3, TimeUnit.SECONDS);
        assertThat(aviso).isNotNull();
        JsonNode eventoAviso = jsonMapper.readTree(aviso);
        assertThat(eventoAviso.get("tipo").asString()).isEqualTo(GerenciadorAssinaturasMesa.EVENTO_REMOVIDO);
        assertThat(eventoAviso.get("mesaId").asString()).isEqualTo(mesaId.toString());

        assertThat(registroUsuarios.findSubscriptions(s -> topico.equals(s.getDestination()))).hasSize(1);
        assertThat(registroUsuarios.findSubscriptions(s -> filaUsuario.equals(s.getDestination()))).isEmpty();

        publicador.publicar(mesaId, "POS_REMOCAO", Map.of("segredo", 123));

        assertThat(eventosMestre.poll(3, TimeUnit.SECONDS)).contains("POS_REMOCAO");
        assertThat(eventosJogadorTopico.poll(300, TimeUnit.MILLISECONDS)).isNull();

        sessaoJogador.subscribe(topico, coletor(eventosJogadorTopico));
        assertThat(erroJogador.get(3, TimeUnit.SECONDS)).isNotNull();
    }
}
