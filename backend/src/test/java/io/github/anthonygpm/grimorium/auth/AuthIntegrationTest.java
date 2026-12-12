package io.github.anthonygpm.grimorium.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Fluxo completo de autenticação por HTTP, como o navegador faria:
 * cada teste tem seu próprio "navegador" (cliente com cookies).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthIntegrationTest {

    @Autowired
    private Environment environment;

    @Autowired
    private JdbcTemplate jdbc;

    private HttpClient navegador;

    @BeforeEach
    void novoNavegador() {
        navegador = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    private URI uri(String caminho) {
        return URI.create("http://localhost:" + environment.getProperty("local.server.port") + caminho);
    }

    private HttpResponse<String> get(String caminho) throws Exception {
        return navegador.send(HttpRequest.newBuilder(uri(caminho)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String caminho, String json) throws Exception {
        var request = HttpRequest.newBuilder(uri(caminho))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return navegador.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String emailUnico() {
        return "teste-" + UUID.randomUUID() + "@grimorium.dev";
    }

    private static String cadastro(String nome, String email, String senha) {
        return """
                {"nomeExibicao": "%s", "email": "%s", "senha": "%s"}""".formatted(nome, email, senha);
    }

    private static String login(String email, String senha) {
        return """
                {"email": "%s", "senha": "%s"}""".formatted(email, senha);
    }

    @Test
    void semLoginOUsuarioAtualDa401() throws Exception {
        assertThat(get("/api/auth/eu").statusCode()).isEqualTo(401);
    }

    @Test
    void cadastroJaDeixaOUsuarioLogado() throws Exception {
        var email = emailUnico();

        var resposta = post("/api/auth/cadastro", cadastro("Anthony", email, "senha-segura"));

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThat(resposta.body()).doesNotContain("senha");
        var eu = get("/api/auth/eu");
        assertThat(eu.statusCode()).isEqualTo(200);
        assertThat(eu.body()).contains("\"nomeExibicao\":\"Anthony\"", email);
    }

    @Test
    void loginFuncionaComEmailEmMaiusculas() throws Exception {
        var email = emailUnico();
        post("/api/auth/cadastro", cadastro("Mestre", email, "senha-segura"));
        novoNavegador();

        var resposta = post("/api/auth/login", login(email.toUpperCase(), "senha-segura"));

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(get("/api/auth/eu").statusCode()).isEqualTo(200);
    }

    @Test
    void senhaErradaDa401ComMensagem() throws Exception {
        var email = emailUnico();
        post("/api/auth/cadastro", cadastro("Mestre", email, "senha-segura"));
        novoNavegador();

        var resposta = post("/api/auth/login", login(email, "senha-errada"));

        assertThat(resposta.statusCode()).isEqualTo(401);
        assertThat(resposta.body()).contains("E-mail ou senha incorretos.");
        assertThat(get("/api/auth/eu").statusCode()).isEqualTo(401);
    }

    @Test
    void emailRepetidoDa409() throws Exception {
        var email = emailUnico();
        post("/api/auth/cadastro", cadastro("Primeiro", email, "senha-segura"));
        novoNavegador();

        var resposta = post("/api/auth/cadastro", cadastro("Segundo", email, "outra-senha"));

        assertThat(resposta.statusCode()).isEqualTo(409);
    }

    @Test
    void dadosInvalidosDa400ComOsCampos() throws Exception {
        var resposta = post("/api/auth/cadastro", cadastro("A", "nao-e-email", "curta"));

        assertThat(resposta.statusCode()).isEqualTo(400);
        assertThat(resposta.body()).contains("nomeExibicao", "email", "senha");
    }

    @Test
    void logoutEncerraASessao() throws Exception {
        post("/api/auth/cadastro", cadastro("Jogador", emailUnico(), "senha-segura"));

        var resposta = post("/api/auth/logout", "");

        assertThat(resposta.statusCode()).isEqualTo(204);
        assertThat(get("/api/auth/eu").statusCode()).isEqualTo(401);
    }

    @Test
    void semCredenciaisDoDiscordOProvedorFicaDesligado() throws Exception {
        var resposta = get("/api/auth/provedores");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).contains("\"senha\":true", "\"discord\":false");
    }

    @Test
    void sessaoFicaNoBancoEOCookieNaoDependeDaMemoriaDoServidor() throws Exception {
        long antes = jdbc.queryForObject("select count(*) from spring_session", Long.class);

        post("/api/auth/cadastro", cadastro("Persistente", emailUnico(), "senha-segura"));

        // A sessão está no PostgreSQL (Spring Session JDBC): um deploy ou o servidor dormir não desloga.
        assertThat(jdbc.queryForObject("select count(*) from spring_session", Long.class)).isGreaterThan(antes);
        assertThat(get("/api/auth/eu").statusCode()).isEqualTo(200);

        // Sair apaga a sessão.
        post("/api/auth/logout", "{}");
        assertThat(get("/api/auth/eu").statusCode()).isEqualTo(401);
    }

    @Test
    void estiloDosDadosComecaNoPadraoEMudaSoParaUmEstiloConhecido() throws Exception {
        post("/api/auth/cadastro", cadastro("Estilosa", emailUnico(), "senha-segura"));
        assertThat(get("/api/auth/eu").body()).contains("\"estiloDados\":\"nanquim\"");

        var valido = put("/api/auth/eu/estilo-dados", "{\"estilo\": \"ornamentado-azul\"}");
        var invalido = put("/api/auth/eu/estilo-dados", "{\"estilo\": \"pavor\"}");

        assertThat(valido.statusCode()).isEqualTo(200);
        assertThat(valido.body()).contains("\"estiloDados\":\"ornamentado-azul\"");
        // O visual do dado de pavor é exclusivo: ninguém escolhe.
        assertThat(invalido.statusCode()).isEqualTo(400);
        assertThat(get("/api/auth/eu").body()).contains("\"estiloDados\":\"ornamentado-azul\"");
    }

    private HttpResponse<String> put(String caminho, String json) throws Exception {
        var request = HttpRequest.newBuilder(uri(caminho))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return navegador.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
