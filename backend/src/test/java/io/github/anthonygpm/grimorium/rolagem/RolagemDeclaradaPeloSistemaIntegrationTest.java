package io.github.anthonygpm.grimorium.rolagem;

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

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sistemas que declaram {@code rolagem} num campo: a aba "Da ficha" e o registro do TTS usam
 * essa expressão (ex.: dado do atributo + dado da perícia) em vez de 1d20 + valor.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RolagemDeclaradaPeloSistemaIntegrationTest {

    @Autowired
    private Environment environment;

    @Autowired
    private JsonMapper json;

    /** Sistema mínimo de "dado + dado": atributo e perícia guardam o número de faces. */
    private static final String SISTEMA = """
            {
              "formato": 1, "id": "%s", "nome": "Dado mais dado", "versao": "1.0.0",
              "campos": [
                { "chave": "fisico", "rotulo": "Físico", "tipo": "inteiro", "padrao": 6, "min": 4, "max": 20 },
                { "chave": "luta", "rotulo": "Luta", "tipo": "inteiro", "padrao": 4, "min": 4, "max": 20,
                  "rolagem": "1d{fisico}+1d{luta}", "teste": true },
                { "chave": "bonus_arma", "rotulo": "Bônus da arma", "tipo": "inteiro", "padrao": 0 },
                { "chave": "dado_de_pavor", "rotulo": "Dado de pavor", "tipo": "inteiro", "padrao": 0 }
              ],
              "derivados": [
                { "chave": "dano", "rotulo": "Dano", "formula": "bonus_arma", "rolagem": "1d{luta}+{bonus_arma}" }
              ],
              "recursos": [ { "chave": "pv", "rotulo": "Pontos de vida", "maximo": "10" } ],
              "dadoDePavor": { "campo": "dado_de_pavor" }
            }""";

    private URI uri(String caminho) {
        return URI.create("http://localhost:" + environment.getProperty("local.server.port") + caminho);
    }

    private HttpResponse<String> post(HttpClient cliente, String caminho, String corpo) throws Exception {
        var pedido = HttpRequest.newBuilder(uri(caminho)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(corpo)).build();
        return cliente.send(pedido, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode criado(HttpResponse<String> resposta) {
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(201);
        return json.readTree(resposta.body());
    }

    private record Mesa(HttpClient cliente, String url, String fichaId) {
    }

    /** Mestre, sistema importado, mesa e uma ficha com Físico d8, Luta d6 e arma +2. */
    private Mesa prepararMesa() throws Exception {
        return prepararMesa(0);
    }

    /** Como {@link #prepararMesa()}, com um dado de pavor de {@code pavor} faces (0 = sem pavor). */
    private Mesa prepararMesa(int pavor) throws Exception {
        var cliente = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        criado(post(cliente, "/api/auth/cadastro", """
                {"nomeExibicao": "Mestra", "email": "dado-%s@grimorium.dev", "senha": "senha-segura"}"""
                .formatted(UUID.randomUUID())));
        String sistema = "dado-" + UUID.randomUUID().toString().substring(0, 8);
        criado(post(cliente, "/api/sistemas", SISTEMA.formatted(sistema)));
        String mesaId = criado(post(cliente, "/api/mesas",
                "{\"nome\": \"Pântano\", \"sistema\": \"" + sistema + "\"}")).get("id").asString();
        String url = "/api/mesas/" + mesaId;
        String fichaId = criado(post(cliente, url + "/fichas", """
                {"nome": "Malik", "valoresBase": {"fisico": 8, "luta": 6, "bonus_arma": 2, "dado_de_pavor": %d}}"""
                .formatted(pavor))).get("id").asString();
        return new Mesa(cliente, url, fichaId);
    }

    private static List<Integer> faces(JsonNode rolagem) {
        List<Integer> faces = new ArrayList<>();
        rolagem.get("dadosRolados").forEach(grupo -> faces.add(grupo.get("lados").asInt()));
        return faces;
    }

    @Test
    void campoComRolagemDeclaradaRolaDadoDoAtributoMaisDadoDaPericia() throws Exception {
        var mesa = prepararMesa();

        var rolagem = criado(post(mesa.cliente(), mesa.url() + "/rolagens/campo",
                "{\"fichaId\": \"" + mesa.fichaId() + "\", \"chave\": \"luta\"}"));

        assertThat(rolagem.get("expressao").asString()).isEqualTo("1d8+1d6");
        assertThat(faces(rolagem)).containsExactly(8, 6);
        assertThat(rolagem.get("total").asInt()).isBetween(2, 14);
        assertThat(rolagem.get("chaveCampo").asString()).isEqualTo("luta");
    }

    @Test
    void bonusExtraEValoresDaFichaEntramNaExpressao() throws Exception {
        var mesa = prepararMesa();

        var luta = criado(post(mesa.cliente(), mesa.url() + "/rolagens/campo",
                "{\"fichaId\": \"" + mesa.fichaId() + "\", \"chave\": \"luta\", \"bonusExtra\": 3}"));
        var dano = criado(post(mesa.cliente(), mesa.url() + "/rolagens/campo",
                "{\"fichaId\": \"" + mesa.fichaId() + "\", \"chave\": \"dano\"}"));

        assertThat(luta.get("expressao").asString()).isEqualTo("1d8+1d6+3");
        assertThat(dano.get("expressao").asString()).isEqualTo("1d6+2");
        assertThat(dano.get("modificador").asInt()).isEqualTo(2);
    }

    @Test
    void rolagemDoTtsUsaOsDadosDaExpressaoDeclarada() throws Exception {
        var mesa = prepararMesa();

        var rolagem = criado(post(mesa.cliente(), mesa.url() + "/rolagens/tts", """
                {"fichaId": "%s", "chave": "luta", "valoresDados": [7, 6]}""".formatted(mesa.fichaId())));

        assertThat(faces(rolagem)).containsExactly(8, 6);
        assertThat(rolagem.get("total").asInt()).isEqualTo(13);
        assertThat(rolagem.get("origem").asString()).isEqualTo("TTS");
    }

    @Test
    void vantagemNaoValeParaRolagemDeDoisDados() throws Exception {
        var mesa = prepararMesa();

        var resposta = post(mesa.cliente(), mesa.url() + "/rolagens/campo",
                "{\"fichaId\": \"" + mesa.fichaId() + "\", \"chave\": \"luta\", \"modo\": \"VANTAGEM\"}");

        assertThat(resposta.statusCode()).isEqualTo(400);
        assertThat(json.readTree(resposta.body()).get("detail").asString()).contains("1d8+1d6");
    }

    @Test
    void campoSemRolagemDeclaradaContinuaComD20() throws Exception {
        var mesa = prepararMesa();

        var rolagem = criado(post(mesa.cliente(), mesa.url() + "/rolagens/campo",
                "{\"fichaId\": \"" + mesa.fichaId() + "\", \"chave\": \"fisico\"}"));

        assertThat(rolagem.get("expressao").asString()).isEqualTo("1d20+8");
    }

    private JsonNode registrarTts(Mesa mesa, String chave, String valores) throws Exception {
        return criado(post(mesa.cliente(), mesa.url() + "/rolagens/tts", """
                {"fichaId": "%s", "chave": "%s", "valoresDados": %s}""".formatted(mesa.fichaId(), chave, valores)));
    }

    private static List<Integer> escolhidos(JsonNode rolagem) {
        List<Integer> escolhidos = new ArrayList<>();
        rolagem.get("dadosRolados").forEach(grupo -> {
            if (!grupo.get("pavor").asBoolean()) {
                grupo.get("escolhidos").forEach(v -> escolhidos.add(v.asInt()));
            }
        });
        return escolhidos;
    }

    @Test
    void dadoDePavorAnulaOsDadosMenoresENaoSoma() throws Exception {
        var mesa = prepararMesa(6);

        // Exemplos da regra: 7 e 2 com pavor 4 -> vale 7; 3 e 1 com pavor 5 -> 0 (falha crítica);
        // 6 e 5 com pavor 3 -> 11. Um empate (dado igual ao pavor) não é anulado.
        var anulaUm = registrarTts(mesa, "luta", "[7, 2, 4]");
        var anulaTodos = registrarTts(mesa, "luta", "[3, 1, 5]");
        var naoAnula = registrarTts(mesa, "luta", "[6, 5, 3]");
        var empate = registrarTts(mesa, "luta", "[4, 2, 4]");

        assertThat(anulaUm.get("total").asInt()).isEqualTo(7);
        assertThat(escolhidos(anulaUm)).containsExactly(7);
        assertThat(anulaTodos.get("total").asInt()).isZero();
        assertThat(naoAnula.get("total").asInt()).isEqualTo(11);
        assertThat(empate.get("total").asInt()).isEqualTo(4);
        var pavor = anulaUm.get("dadosRolados").get(2);
        assertThat(pavor.get("pavor").asBoolean()).isTrue();
        assertThat(pavor.get("lados").asInt()).isEqualTo(6);
        assertThat(pavor.get("valores").get(0).asInt()).isEqualTo(4);
    }

    @Test
    void pavorRolaJuntoSoNosTestesDeFichasQueTemPavor() throws Exception {
        var comPavor = prepararMesa(8);
        var semPavor = prepararMesa(0);

        var teste = criado(post(comPavor.cliente(), comPavor.url() + "/rolagens/campo",
                "{\"fichaId\": \"" + comPavor.fichaId() + "\", \"chave\": \"luta\"}"));
        var naoTeste = criado(post(comPavor.cliente(), comPavor.url() + "/rolagens/campo",
                "{\"fichaId\": \"" + comPavor.fichaId() + "\", \"chave\": \"dano\"}"));
        var fichaSemPavor = criado(post(semPavor.cliente(), semPavor.url() + "/rolagens/campo",
                "{\"fichaId\": \"" + semPavor.fichaId() + "\", \"chave\": \"luta\"}"));

        assertThat(faces(teste)).containsExactly(8, 6, 8);
        assertThat(teste.get("dadosRolados").get(2).get("pavor").asBoolean()).isTrue();
        assertThat(faces(naoTeste)).containsExactly(6);
        assertThat(faces(fichaSemPavor)).containsExactly(8, 6);
    }

    @Test
    void rolagemGuardaOEstiloDosDadosDeQuemRolou() throws Exception {
        var mesa = prepararMesa();
        var mudou = mesa.cliente().send(HttpRequest.newBuilder(uri("/api/auth/eu/estilo-dados"))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{\"estilo\": \"galaxia\"}")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(mudou.statusCode()).isEqualTo(200);

        var rolagem = criado(post(mesa.cliente(), mesa.url() + "/rolagens",
                "{\"expressao\": \"1d20\"}"));

        assertThat(rolagem.get("autorEstiloDados").asString()).isEqualTo("galaxia");
    }
}
