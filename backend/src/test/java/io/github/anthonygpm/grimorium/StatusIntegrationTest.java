package io.github.anthonygpm.grimorium;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

/**
 * Sobe a aplicação inteira contra um PostgreSQL real
 * (o do Docker Compose localmente, ou o serviço do CI).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StatusIntegrationTest {

    @Autowired
    private Environment environment;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> get(String caminho) throws Exception {
        String porta = environment.getProperty("local.server.port");
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho)).GET().build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void statusInformaQueOBancoEstaDisponivel() throws Exception {
        var resposta = get("/api/status");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).contains("\"bancoDisponivel\":true");
    }

    @Test
    void healthDoActuatorEstaUp() throws Exception {
        var resposta = get("/actuator/health");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void contratoOpenApiEstaPublicado() throws Exception {
        var resposta = get("/api/docs");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).contains("/api/status");
    }

    @Test
    void frontAbreSemLoginMasAApiContinuaProtegida() throws Exception {
        // Em produção o Spring serve o front (src/main/resources/static); nos testes há um index.html de exemplo.
        var paginaInicial = get("/");

        assertThat(paginaInicial.statusCode()).isEqualTo(200);
        assertThat(paginaInicial.body()).contains("Grimorium");
        assertThat(get("/api/mesas").statusCode()).isEqualTo(401);
        assertThat(get("/ws").statusCode()).isEqualTo(401);
    }
}
