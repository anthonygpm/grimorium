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
                  "rolagem": "1d{fisico}+1d{luta}" },
                { "chave": "bonus_arma", "rotulo": "Bônus da arma", "tipo": "inteiro", "padrao": 0 }
              ],
              "derivados": [
                { "chave": "dano", "rotulo": "Dano", "formula": "bonus_arma", "rolagem": "1d{luta}+{bonus_arma}" }
              ],
              "recursos": [ { "chave": "pv", "rotulo": "Pontos de vida", "maximo": "10" } ]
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
                {"nome": "Malik", "valoresBase": {"fisico": 8, "luta": 6, "bonus_arma": 2}}""")).get("id").asString();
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
}
