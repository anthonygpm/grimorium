package io.github.anthonygpm.grimorium.encontro;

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
 * Testes de integração do controle de encontro, iniciativa, avanço/retorno de turno,
 * restrição estrita ao mestre, concorrência e broadcast em tempo real.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EncontroIntegrationTest {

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
        String email = "encontro-" + UUID.randomUUID() + "@grimorium.dev";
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
        var builder = HttpRequest.newBuilder(uri(caminho));
        if (json == null || json.isBlank()) {
            builder.POST(HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json));
        }
        return sessao.cliente().send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> put(SessaoHttp sessao, String caminho, String json) throws Exception {
        return sessao.cliente().send(
                HttpRequest.newBuilder(uri(caminho))
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> delete(SessaoHttp sessao, String caminho) throws Exception {
        return sessao.cliente().send(
                HttpRequest.newBuilder(uri(caminho)).DELETE().build(),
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

    private UUID criarEstadoFicha(SessaoHttp sessao, UUID mesaId, String nomePersonagem) throws Exception {
        var resp = post(sessao, "/api/mesas/" + mesaId + "/fichas", """
                {"nome": "%s", "valoresBase": {"destreza": 14}}""".formatted(nomePersonagem));
        assertThat(resp.statusCode()).isEqualTo(201);
        return UUID.fromString(jsonMapper.readTree(resp.body()).get("id").asString());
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
    void cicloCompletoDoEncontroIniciativaOrdemETurnos() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        UUID mesaId = criarMesa(mestre, "Masmorra");
        adicionarJogador(mesaId, jogador.usuarioId());
        UUID fichaJogadorId = criarEstadoFicha(jogador, mesaId, "Thordin");

        String base = "/api/mesas/" + mesaId + "/encontro";

        // Antes de iniciar, encontro deve estar inativo.
        JsonNode inicial = jsonMapper.readTree(get(mestre, base).body());
        assertThat(inicial.get("ativo").asBoolean()).isFalse();
        assertThat(inicial.get("encontro").isNull()).isTrue();

        // Inicia encontro e impede iniciar segundo encontro simultâneo (409).
        var iniciarResp = post(mestre, base, """
                {"nome": "Emboscada Goblin"}""");
        assertThat(iniciarResp.statusCode()).isEqualTo(201);
        JsonNode iniciado = jsonMapper.readTree(iniciarResp.body());
        assertThat(iniciado.get("ativo").asBoolean()).isTrue();
        assertThat(iniciado.get("encontro").get("nome").asString()).isEqualTo("Emboscada Goblin");
        assertThat(iniciado.get("encontro").get("rodada").asInt()).isEqualTo(1);

        assertThat(post(mestre, base, "{\"nome\": \"Outro\"}").statusCode()).isEqualTo(409);

        // Adiciona ficha rolando iniciativa (destreza 14 -> iniciativa = +2 -> 1..20 + 2 = [3, 22]).
        var addFichaResp = post(mestre, base + "/combatentes", """
                {"fichaId": "%s", "rolarIniciativa": true}""".formatted(fichaJogadorId));
        assertThat(addFichaResp.statusCode()).isEqualTo(201);
        JsonNode aposFicha = jsonMapper.readTree(addFichaResp.body()).get("encontro");
        assertThat(aposFicha.get("combatentes")).singleElement().satisfies(c -> {
            assertThat(c.get("nome").asString()).isEqualTo("Thordin");
            assertThat(c.get("fichaId").asString()).isEqualTo(fichaJogadorId.toString());
            assertThat(c.get("npc").asBoolean()).isFalse();
            assertThat(c.get("bonusIniciativa").asInt()).isEqualTo(2);
            assertThat(c.get("iniciativa").asInt()).isBetween(3, 22);
        });

        // Adiciona dois NPCs com iniciativa manual (25 fica em 1º, 1 fica em 3º).
        assertThat(post(mestre, base + "/combatentes", """
                {"nome": "Goblin Arqueiro", "npc": true, "iniciativa": 25}""").statusCode()).isEqualTo(201);
        var addLentoResp = post(mestre, base + "/combatentes", """
                {"nome": "Ogro Lento", "npc": true, "iniciativa": 1}""");
        assertThat(addLentoResp.statusCode()).isEqualTo(201);

        JsonNode listaOrdenada = jsonMapper.readTree(addLentoResp.body()).get("encontro").get("combatentes");
        assertThat(listaOrdenada).hasSize(3);
        assertThat(listaOrdenada.get(0).get("nome").asString()).isEqualTo("Goblin Arqueiro");
        assertThat(listaOrdenada.get(1).get("nome").asString()).isEqualTo("Thordin");
        assertThat(listaOrdenada.get(2).get("nome").asString()).isEqualTo("Ogro Lento");

        // Avança os 3 turnos e valida virada para rodada 2 no índice 0.
        assertThat(jsonMapper.readTree(post(mestre, base + "/proximo-turno", null).body())
                .get("encontro").get("indiceTurno").asInt()).isEqualTo(1);
        assertThat(jsonMapper.readTree(post(mestre, base + "/proximo-turno", null).body())
                .get("encontro").get("indiceTurno").asInt()).isEqualTo(2);

        JsonNode rodada2 = jsonMapper.readTree(post(mestre, base + "/proximo-turno", null).body()).get("encontro");
        assertThat(rodada2.get("rodada").asInt()).isEqualTo(2);
        assertThat(rodada2.get("indiceTurno").asInt()).isEqualTo(0);
        assertThat(rodada2.get("combatentes").get(0).get("turnoAtual").asBoolean()).isTrue();

        // Volta turno da rodada 2 índice 0 -> rodada 1 índice 2.
        JsonNode voltou = jsonMapper.readTree(post(mestre, base + "/turno-anterior", null).body()).get("encontro");
        assertThat(voltou.get("rodada").asInt()).isEqualTo(1);
        assertThat(voltou.get("indiceTurno").asInt()).isEqualTo(2);

        // Volta até o início e garante trava em rodada 1, índice 0.
        post(mestre, base + "/turno-anterior", null);
        post(mestre, base + "/turno-anterior", null);
        JsonNode travado = jsonMapper.readTree(post(mestre, base + "/turno-anterior", null).body()).get("encontro");
        assertThat(travado.get("rodada").asInt()).isEqualTo(1);
        assertThat(travado.get("indiceTurno").asInt()).isEqualTo(0);

        // Reordenação manual: coloca Ogro Lento -> Thordin -> Goblin Arqueiro.
        String idGoblin = listaOrdenada.get(0).get("id").asString();
        String idThordin = listaOrdenada.get(1).get("id").asString();
        String idOgro = listaOrdenada.get(2).get("id").asString();

        assertThat(put(mestre, base + "/ordem", """
                {"combatenteIds": ["%s", "%s"]}""".formatted(idOgro, idThordin)).statusCode()).isEqualTo(400);

        var reordResp = put(mestre, base + "/ordem", """
                {"combatenteIds": ["%s", "%s", "%s"]}""".formatted(idOgro, idThordin, idGoblin));
        assertThat(reordResp.statusCode()).isEqualTo(200);
        JsonNode reordenado = jsonMapper.readTree(reordResp.body()).get("encontro").get("combatentes");
        assertThat(reordenado.get(0).get("nome").asString()).isEqualTo("Ogro Lento");
        assertThat(reordenado.get(1).get("nome").asString()).isEqualTo("Thordin");
        assertThat(reordenado.get(2).get("nome").asString()).isEqualTo("Goblin Arqueiro");

        // Avança para o índice 1 (Thordin) e remove o índice 0 (Ogro): Thordin continua sendo o turno atual (índice 0).
        post(mestre, base + "/proximo-turno", null);
        var aposRemoverResp = delete(mestre, base + "/combatentes/" + idOgro);
        assertThat(aposRemoverResp.statusCode()).isEqualTo(200);
        JsonNode aposRemover = jsonMapper.readTree(aposRemoverResp.body()).get("encontro");
        assertThat(aposRemover.get("indiceTurno").asInt()).isEqualTo(0);
        assertThat(aposRemover.get("combatenteAtualId").asString()).isEqualTo(idThordin);
        assertThat(aposRemover.get("combatentes")).hasSize(2);

        // Encerra encontro e confirma estado inativo.
        var encerrarResp = delete(mestre, base);
        assertThat(encerrarResp.statusCode()).isEqualTo(200);
        assertThat(jsonMapper.readTree(encerrarResp.body()).get("ativo").asBoolean()).isFalse();
        assertThat(jsonMapper.readTree(get(mestre, base).body()).get("ativo").asBoolean()).isFalse();
    }

    @Test
    void apenasMestreControlaEncontroJogadorSoConsultaEEstranhoRecebe404() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        SessaoHttp estranho = cadastrarELogar("Estranho");
        UUID mesaId = criarMesa(mestre, "Permissões");
        adicionarJogador(mesaId, jogador.usuarioId());

        String base = "/api/mesas/" + mesaId + "/encontro";

        // Jogador não pode iniciar encontro (403); estranho recebe 404.
        assertThat(post(jogador, base, "{\"nome\": \"Golpe\"}").statusCode()).isEqualTo(403);
        assertThat(get(estranho, base).statusCode()).isEqualTo(404);
        assertThat(post(estranho, base, "{\"nome\": \"Invasão\"}").statusCode()).isEqualTo(404);

        // Mestre inicia com dois combatentes; jogador pode apenas consultar.
        JsonNode iniciado = jsonMapper.readTree(post(mestre, base, """
                {
                  "nome": "Batalha",
                  "combatentes": [
                    {"nome": "A", "iniciativa": 15},
                    {"nome": "B", "iniciativa": 10}
                  ]
                }""").body()).get("encontro");
        String idA = iniciado.get("combatentes").get(0).get("id").asString();
        String idB = iniciado.get("combatentes").get(1).get("id").asString();

        assertThat(get(jogador, base).statusCode()).isEqualTo(200);

        // Todas as mutações retornam 403 para o jogador.
        assertThat(post(jogador, base + "/combatentes", "{\"nome\": \"C\", \"iniciativa\": 5}").statusCode())
                .isEqualTo(403);
        assertThat(delete(jogador, base + "/combatentes/" + idA).statusCode()).isEqualTo(403);
        assertThat(put(jogador, base + "/ordem", """
                {"combatenteIds": ["%s", "%s"]}""".formatted(idB, idA)).statusCode()).isEqualTo(403);
        assertThat(post(jogador, base + "/ordenar-por-iniciativa", null).statusCode()).isEqualTo(403);
        assertThat(post(jogador, base + "/proximo-turno", null).statusCode()).isEqualTo(403);
        assertThat(post(jogador, base + "/turno-anterior", null).statusCode()).isEqualTo(403);
        assertThat(delete(jogador, base).statusCode()).isEqualTo(403);

        // Estranho recebe 404 mesmo nos sub-recursos do encontro.
        assertThat(post(estranho, base + "/proximo-turno", null).statusCode()).isEqualTo(404);
        assertThat(delete(estranho, base).statusCode()).isEqualTo(404);
    }

    @Test
    void atualizacoesDeEncontroETurnoChegamEmTempoRealParaMesa() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        SessaoHttp jogador = cadastrarELogar("Jogador");
        UUID mesaId = criarMesa(mestre, "Tempo Real");
        adicionarJogador(mesaId, jogador.usuarioId());

        String topico = PublicadorDaMesa.topicoDaMesa(mesaId);
        BlockingQueue<String> eventosMestre = new LinkedBlockingQueue<>();
        BlockingQueue<String> eventosJogador = new LinkedBlockingQueue<>();

        StompSession wsMestre = conectarStomp(mestre);
        StompSession wsJogador = conectarStomp(jogador);
        wsMestre.subscribe(topico, coletor(eventosMestre));
        wsJogador.subscribe(topico, coletor(eventosJogador));
        aguardarAssinaturas(topico, 2);

        String base = "/api/mesas/" + mesaId + "/encontro";

        assertThat(post(mestre, base, """
                {
                  "nome": "Duelo",
                  "combatentes": [
                    {"nome": "Heroi", "iniciativa": 18},
                    {"nome": "Lich", "npc": true, "iniciativa": 14}
                  ]
                }""").statusCode()).isEqualTo(201);

        JsonNode evInicioMestre = jsonMapper.readTree(eventosMestre.poll(3, TimeUnit.SECONDS));
        JsonNode evInicioJogador = jsonMapper.readTree(eventosJogador.poll(3, TimeUnit.SECONDS));
        assertThat(evInicioMestre.get("tipo").asString()).isEqualTo(EncontroService.EVENTO_ATUALIZADO);
        assertThat(evInicioJogador.get("tipo").asString()).isEqualTo(EncontroService.EVENTO_ATUALIZADO);
        assertThat(evInicioJogador.get("dados").get("ativo").asBoolean()).isTrue();
        assertThat(evInicioJogador.get("dados").get("encontro").get("indiceTurno").asInt()).isEqualTo(0);

        assertThat(post(mestre, base + "/proximo-turno", null).statusCode()).isEqualTo(200);
        JsonNode evTurnoJogador = jsonMapper.readTree(eventosJogador.poll(3, TimeUnit.SECONDS));
        assertThat(evTurnoJogador.get("dados").get("encontro").get("indiceTurno").asInt()).isEqualTo(1);
        eventosMestre.poll(3, TimeUnit.SECONDS);

        assertThat(post(mestre, base + "/turno-anterior", null).statusCode()).isEqualTo(200);
        JsonNode evVoltarJogador = jsonMapper.readTree(eventosJogador.poll(3, TimeUnit.SECONDS));
        assertThat(evVoltarJogador.get("dados").get("encontro").get("indiceTurno").asInt()).isEqualTo(0);
        eventosMestre.poll(3, TimeUnit.SECONDS);

        assertThat(delete(mestre, base).statusCode()).isEqualTo(200);
        JsonNode evFimJogador = jsonMapper.readTree(eventosJogador.poll(3, TimeUnit.SECONDS));
        assertThat(evFimJogador.get("dados").get("ativo").asBoolean()).isFalse();
    }

    @Test
    void avancarTurnoSimultaneoNaoPerdeAtualizacao() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        UUID mesaId = criarMesa(mestre, "Concorrência");
        String base = "/api/mesas/" + mesaId + "/encontro";

        assertThat(post(mestre, base, """
                {
                  "nome": "Arena",
                  "combatentes": [
                    {"nome": "C1", "iniciativa": 20},
                    {"nome": "C2", "iniciativa": 15},
                    {"nome": "C3", "iniciativa": 10},
                    {"nome": "C4", "iniciativa": 5}
                  ]
                }""").statusCode()).isEqualTo(201);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var barreira = new CyclicBarrier(2);
            Future<Integer> r1 = pool.submit(() -> {
                barreira.await(5, TimeUnit.SECONDS);
                return post(mestre, base + "/proximo-turno", null).statusCode();
            });
            Future<Integer> r2 = pool.submit(() -> {
                barreira.await(5, TimeUnit.SECONDS);
                return post(mestre, base + "/proximo-turno", null).statusCode();
            });
            assertThat(r1.get(10, TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(r2.get(10, TimeUnit.SECONDS)).isEqualTo(200);
        } finally {
            pool.shutdownNow();
        }

        JsonNode estadoFinal = jsonMapper.readTree(get(mestre, base).body()).get("encontro");
        assertThat(estadoFinal.get("indiceTurno").asInt()).isEqualTo(2);
    }

    @Test
    void adicionarCombatenteComFichaInexistenteOuDeOutraMesaDa404() throws Exception {
        SessaoHttp mestre = cadastrarELogar("Mestre");
        UUID mesaId = criarMesa(mestre, "Mesa Principal");
        UUID outraMesaId = criarMesa(mestre, "Outra Mesa");
        UUID fichaOutraMesa = criarEstadoFicha(mestre, outraMesaId, "Personagem Estrangeiro");

        String base = "/api/mesas/" + mesaId + "/encontro";
        assertThat(post(mestre, base, "{\"nome\": \"Combate\"}").statusCode()).isEqualTo(201);

        assertThat(post(mestre, base + "/combatentes", """
                {"fichaId": "%s", "nome": "Fantasma", "rolarIniciativa": true}""".formatted(UUID.randomUUID()))
                .statusCode()).isEqualTo(404);
        assertThat(post(mestre, base + "/combatentes", """
                {"fichaId": "%s", "rolarIniciativa": true}""".formatted(fichaOutraMesa))
                .statusCode()).isEqualTo(404);

        JsonNode encontro = jsonMapper.readTree(get(mestre, base).body()).get("encontro");
        assertThat(encontro.get("combatentes")).isEmpty();
    }
}
