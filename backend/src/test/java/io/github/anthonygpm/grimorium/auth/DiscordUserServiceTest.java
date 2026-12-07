package io.github.anthonygpm.grimorium.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.auth.DiscordUserService.DadosDiscord;
import io.github.anthonygpm.grimorium.usuario.Usuario;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;

/**
 * Regras de vinculação de conta do Discord, testadas sem falar com o Discord.
 */
@SpringBootTest
@Transactional
class DiscordUserServiceTest {

    @Autowired
    private DiscordUserService servico;

    @Autowired
    private UsuarioRepository usuarios;

    private static String idDiscord() {
        return String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits()));
    }

    private static String emailUnico() {
        return "discord-" + UUID.randomUUID() + "@grimorium.dev";
    }

    @Test
    void primeiroLoginCriaContaNova() {
        var discord = new DadosDiscord(idDiscord(), "Bardo", emailUnico(), true);

        Usuario usuario = servico.encontrarOuCriar(discord);

        assertThat(usuario.getDiscordId()).isEqualTo(discord.id());
        assertThat(usuario.getNomeExibicao()).isEqualTo("Bardo");
        assertThat(usuario.getSenhaHash()).isNull();
    }

    @Test
    void segundoLoginReusaAMesmaConta() {
        var discord = new DadosDiscord(idDiscord(), "Bardo", emailUnico(), true);

        var primeiro = servico.encontrarOuCriar(discord);
        var segundo = servico.encontrarOuCriar(discord);

        assertThat(segundo.getId()).isEqualTo(primeiro.getId());
    }

    @Test
    void emailVerificadoVinculaAContaComSenhaExistente() {
        var email = emailUnico();
        var existente = usuarios.save(Usuario.comSenha("Anthony", email, "{noop}x"));

        var usuario = servico.encontrarOuCriar(new DadosDiscord(idDiscord(), "anthony_dc", email, true));

        assertThat(usuario.getId()).isEqualTo(existente.getId());
        assertThat(usuario.getDiscordId()).isNotNull();
    }

    @Test
    void emailNaoVerificadoNuncaVinculaContaDeOutraPessoa() {
        var email = emailUnico();
        var existente = usuarios.save(Usuario.comSenha("Vítima", email, "{noop}x"));

        var usuario = servico.encontrarOuCriar(new DadosDiscord(idDiscord(), "Invasor", email, false));

        assertThat(usuario.getId()).isNotEqualTo(existente.getId());
        assertThat(usuario.getEmail()).isNull();
    }
}
