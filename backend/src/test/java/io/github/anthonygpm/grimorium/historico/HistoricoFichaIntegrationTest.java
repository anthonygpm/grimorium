package io.github.anthonygpm.grimorium.historico;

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

import io.github.anthonygpm.grimorium.mesa.MesaRepository;
import io.github.anthonygpm.grimorium.mesa.Papel;
import io.github.anthonygpm.grimorium.mesa.Participacao;
import io.github.anthonygpm.grimorium.mesa.ParticipacaoRepository;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Testes de integração do registro e consulta de alterações de fichas (issue #20). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HistoricoFichaIntegrationTest {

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

    private static final String GUERREIRO_INICIAL = """
            {"nivel": 5, "dado_de_vida": 10, "forca": 16, "destreza": 14, "constituicao": 15,
             "prof_atletismo": true, "ca_armadura": 16, "limite_destreza_ca": 0, "bonus_escudo": 2}""";

    private static final String GUERREIRO_ATUALIZADO = """
            {"nivel": 5, "dado_de_vida": 10, "forca": 18, "destreza": 14, "constituicao": 15,
             "prof_atletismo": false, "ca_armadura": 16, "limite_destreza_ca": 0, "bonus_escudo": 2}""";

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
                {"nomeExibicao": "%s", "email": "hist-%s@grimorium.dev", "senha": "senha-segura"}"""
                .formatted(nome, UUID.randomUUID()));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return new Sessao(sessao.cliente(), UUID.fromString(json.readTree(resposta.body()).get("id").asString()));
    }

    private UUID criarMesa(Sessao mestre) throws Exception {
        var resposta = enviar(mestre, "POST", "/api/mesas", "{\"nome\": \"Mesa Histórico\", \"sistema\": \"dnd5e\"}");
        assertThat(resposta.statusCode()).isEqualTo(201);
        return UUID.fromString(json.readTree(resposta.body()).get("id").asString());
    }

    private void adicionarJogador(UUID mesaId, Sessao jogador) {
        participacoes.save(new Participacao(mesas.findById(mesaId).orElseThrow(),
                usuarios.findById(jogador.usuarioId()).orElseThrow(), Papel.JOGADOR));
    }

    @Test
    void registraTodasAlteracoesDePvRecursosEValoresBaseParaOMestre() throws Exception {
        Sessao mestre = entrar("Mestre");
        Sessao jogador = entrar("Jogador Thorin");
        UUID mesaId = criarMesa(mestre);
        adicionarJogador(mesaId, jogador);

        var criarResp = enviar(jogador, "POST", "/api/mesas/" + mesaId + "/fichas", """
                {"nome": "Thorin", "valoresBase": %s}""".formatted(GUERREIRO_INICIAL));
        assertThat(criarResp.statusCode()).isEqualTo(201);
        UUID fichaId = UUID.fromString(json.readTree(criarResp.body()).get("id").asString());

        String urlEstado = "/api/mesas/" + mesaId + "/estados/" + fichaId;

        // PV temporário = 5
        assertThat(enviar(jogador, "PUT", urlEstado + "/pv-temporario", "{\"valor\": 5}").statusCode())
                .isEqualTo(200);
        // Dano = 12 (absorve 5 do temp e reduz 7 de PV: 44 -> 37)
        assertThat(enviar(mestre, "POST", urlEstado + "/dano", "{\"valor\": 12}").statusCode())
                .isEqualTo(200);
        // Cura = 4 (37 -> 41)
        assertThat(enviar(jogador, "POST", urlEstado + "/cura", "{\"valor\": 4}").statusCode())
                .isEqualTo(200);
        // Gasta 1 dado de vida (5/5 -> 4/5)
        assertThat(enviar(jogador, "PUT", urlEstado + "/recursos/dados_de_vida", "{\"gasto\": 1}").statusCode())
                .isEqualTo(200);
        // Altera nome e valores base (forca 16->18, prof_atletismo true->false)
        assertThat(enviar(jogador, "PUT", "/api/mesas/" + mesaId + "/fichas/" + fichaId, """
                {"nome": "Thorin Escudo", "valoresBase": %s}""".formatted(GUERREIRO_ATUALIZADO)).statusCode())
                .isEqualTo(200);

        var histResp = enviar(mestre, "GET", "/api/mesas/" + mesaId + "/fichas/" + fichaId + "/historico", null);
        assertThat(histResp.statusCode()).isEqualTo(200);

        List<JsonNode> registros = new ArrayList<>();
        json.readTree(histResp.body()).forEach(registros::add);

        assertThat(registros).isNotEmpty();
        assertThat(registros).allSatisfy(r -> {
            assertThat(r.get("fichaId").asString()).isEqualTo(fichaId.toString());
            assertThat(r.get("autorNome").asString()).isNotBlank();
            assertThat(r.get("ocorridoEm").asString()).isNotBlank();
        });

        assertThat(registros).anySatisfy(r -> {
            assertThat(r.get("tipo").asString()).isEqualTo("FICHA");
            assertThat(r.get("campo").asString()).isEqualTo("ficha");
            assertThat(r.get("valorNovo").asString()).isEqualTo("Thorin");
            assertThat(r.get("autorId").asString()).isEqualTo(jogador.usuarioId().toString());
        });
        assertThat(registros).anySatisfy(r -> {
            assertThat(r.get("tipo").asString()).isEqualTo("PV_TEMPORARIO");
            assertThat(r.get("campo").asString()).isEqualTo("pv_temporario");
            assertThat(r.get("valorAnterior").asString()).isEqualTo("0");
            assertThat(r.get("valorNovo").asString()).isEqualTo("5");
        });
        assertThat(registros).anySatisfy(r -> {
            assertThat(r.get("tipo").asString()).isEqualTo("PV_TEMPORARIO");
            assertThat(r.get("valorAnterior").asString()).isEqualTo("5");
            assertThat(r.get("valorNovo").asString()).isEqualTo("0");
            assertThat(r.get("autorId").asString()).isEqualTo(mestre.usuarioId().toString());
        });
        assertThat(registros).anySatisfy(r -> {
            assertThat(r.get("tipo").asString()).isEqualTo("PV");
            assertThat(r.get("valorAnterior").asString()).isEqualTo("44");
            assertThat(r.get("valorNovo").asString()).isEqualTo("37");
            assertThat(r.get("autorId").asString()).isEqualTo(mestre.usuarioId().toString());
        });
        assertThat(registros).anySatisfy(r -> {
            assertThat(r.get("tipo").asString()).isEqualTo("PV");
            assertThat(r.get("valorAnterior").asString()).isEqualTo("37");
            assertThat(r.get("valorNovo").asString()).isEqualTo("41");
            assertThat(r.get("autorId").asString()).isEqualTo(jogador.usuarioId().toString());
        });
        assertThat(registros).anySatisfy(r -> {
            assertThat(r.get("tipo").asString()).isEqualTo("RECURSO");
            assertThat(r.get("campo").asString()).isEqualTo("dados_de_vida");
            assertThat(r.get("valorAnterior").asString()).isEqualTo("5/5");
            assertThat(r.get("valorNovo").asString()).isEqualTo("4/5");
        });
        assertThat(registros).anySatisfy(r -> {
            assertThat(r.get("tipo").asString()).isEqualTo("FICHA");
            assertThat(r.get("campo").asString()).isEqualTo("nome");
            assertThat(r.get("valorAnterior").asString()).isEqualTo("Thorin");
            assertThat(r.get("valorNovo").asString()).isEqualTo("Thorin Escudo");
        });
        assertThat(registros).anySatisfy(r -> {
            assertThat(r.get("tipo").asString()).isEqualTo("VALOR_BASE");
            assertThat(r.get("campo").asString()).isEqualTo("forca");
            assertThat(r.get("valorAnterior").asString()).isEqualTo("16");
            assertThat(r.get("valorNovo").asString()).isEqualTo("18");
        });
        assertThat(registros).anySatisfy(r -> {
            assertThat(r.get("tipo").asString()).isEqualTo("VALOR_BASE");
            assertThat(r.get("campo").asString()).isEqualTo("prof_atletismo");
            assertThat(r.get("valorAnterior").asString()).isEqualTo("true");
            assertThat(r.get("valorNovo").asString()).isEqualTo("false");
        });
    }

    @Test
    void apenasMestreConsultaHistoricoEEstranhoOuOutraMesaRecebe404() throws Exception {
        Sessao mestre = entrar("Mestre");
        Sessao jogador = entrar("Jogador");
        Sessao estranho = entrar("Estranho");
        UUID mesaId = criarMesa(mestre);
        UUID outraMesaId = criarMesa(mestre);
        adicionarJogador(mesaId, jogador);

        var criarResp = enviar(jogador, "POST", "/api/mesas/" + mesaId + "/fichas", """
                {"nome": "Elfo", "valoresBase": %s}""".formatted(GUERREIRO_INICIAL));
        UUID fichaId = UUID.fromString(json.readTree(criarResp.body()).get("id").asString());

        var criarOutraResp = enviar(mestre, "POST", "/api/mesas/" + outraMesaId + "/fichas", """
                {"nome": "NPC Outra Mesa", "valoresBase": %s}""".formatted(GUERREIRO_INICIAL));
        UUID fichaOutraMesa = UUID.fromString(json.readTree(criarOutraResp.body()).get("id").asString());

        // Jogador (mesmo dono da ficha) recebe 403
        assertThat(enviar(jogador, "GET", "/api/mesas/" + mesaId + "/fichas/" + fichaId + "/historico", null)
                .statusCode()).isEqualTo(403);

        // Estranho recebe 404
        assertThat(enviar(estranho, "GET", "/api/mesas/" + mesaId + "/fichas/" + fichaId + "/historico", null)
                .statusCode()).isEqualTo(404);

        // Ficha inexistente ou de outra mesa recebe 404
        assertThat(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/fichas/" + UUID.randomUUID() + "/historico", null)
                .statusCode()).isEqualTo(404);
        assertThat(enviar(mestre, "GET", "/api/mesas/" + mesaId + "/fichas/" + fichaOutraMesa + "/historico", null)
                .statusCode()).isEqualTo(404);
    }
}
