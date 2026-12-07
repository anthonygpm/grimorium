package io.github.anthonygpm.grimorium.auth;

import java.util.Map;
import java.util.Optional;

import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.usuario.Usuario;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;

/**
 * Depois que o Discord autoriza, encontra ou cria o usuário correspondente.
 *
 * Ordem de busca:
 * 1. Conta já vinculada a este Discord.
 * 2. Conta com o mesmo e-mail, só se o Discord confirmar que o e-mail é verificado
 *    (sem isso, alguém poderia tomar a conta de outra pessoa cadastrando o e-mail dela no Discord).
 * 3. Nenhuma: cria uma conta nova só com Discord.
 */
@Service
public class DiscordUserService extends DefaultOAuth2UserService {

    private final UsuarioRepository usuarios;

    public DiscordUserService(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest request) {
        Map<String, Object> atributos = super.loadUser(request).getAttributes();
        return UsuarioPrincipal.deDiscord(encontrarOuCriar(DadosDiscord.de(atributos)), atributos);
    }

    Usuario encontrarOuCriar(DadosDiscord discord) {
        return usuarios.findByDiscordId(discord.id())
                .or(() -> vincularPorEmailVerificado(discord))
                .orElseGet(() -> usuarios.save(
                        Usuario.comDiscord(discord.nomeExibicao(), discord.id(), emailSeLivre(discord))));
    }

    private Optional<Usuario> vincularPorEmailVerificado(DadosDiscord discord) {
        if (discord.email() == null || !discord.emailVerificado()) {
            return Optional.empty();
        }
        return usuarios.findByEmailIgnoreCase(discord.email()).map(usuario -> {
            usuario.vincularDiscord(discord.id());
            return usuario;
        });
    }

    private String emailSeLivre(DadosDiscord discord) {
        if (discord.email() == null || !discord.emailVerificado() || usuarios.existsByEmailIgnoreCase(discord.email())) {
            return null;
        }
        return discord.email().toLowerCase();
    }

    record DadosDiscord(String id, String nomeExibicao, String email, boolean emailVerificado) {

        static DadosDiscord de(Map<String, Object> atributos) {
            String id = String.valueOf(atributos.get("id"));
            Object globalName = atributos.get("global_name");
            String nome = globalName != null ? globalName.toString() : String.valueOf(atributos.get("username"));
            Object email = atributos.get("email");
            boolean verificado = Boolean.TRUE.equals(atributos.get("verified"));
            return new DadosDiscord(id, limitar(nome), email != null ? email.toString() : null, verificado);
        }

        private static String limitar(String nome) {
            return nome.length() > 40 ? nome.substring(0, 40) : nome;
        }
    }
}
