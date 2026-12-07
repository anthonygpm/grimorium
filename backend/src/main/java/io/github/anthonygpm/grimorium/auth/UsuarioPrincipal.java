package io.github.anthonygpm.grimorium.auth;

import java.io.Serial;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;

import io.github.anthonygpm.grimorium.usuario.Usuario;

/**
 * Usuário autenticado, igual para login por senha e por Discord.
 * Assim o resto da aplicação nunca precisa saber como a pessoa entrou.
 */
public final class UsuarioPrincipal implements UserDetails, OAuth2User, CredentialsContainer {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final List<GrantedAuthority> PERMISSOES = List.of(new SimpleGrantedAuthority("ROLE_USUARIO"));

    private final UUID id;
    private final String nomeExibicao;
    private final String email;
    private String senhaHash;
    private final HashMap<String, Object> atributos;

    private UsuarioPrincipal(Usuario usuario, Map<String, Object> atributos) {
        this.id = usuario.getId();
        this.nomeExibicao = usuario.getNomeExibicao();
        this.email = usuario.getEmail();
        this.senhaHash = usuario.getSenhaHash();
        this.atributos = new HashMap<>(atributos);
    }

    public static UsuarioPrincipal deSenha(Usuario usuario) {
        return new UsuarioPrincipal(usuario, Map.of());
    }

    public static UsuarioPrincipal deDiscord(Usuario usuario, Map<String, Object> atributosDiscord) {
        return new UsuarioPrincipal(usuario, atributosDiscord);
    }

    public UUID getId() {
        return id;
    }

    public String getNomeExibicao() {
        return nomeExibicao;
    }

    public String getEmail() {
        return email;
    }

    // UserDetails

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public String getPassword() {
        return senhaHash;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return PERMISSOES;
    }

    // OAuth2User

    @Override
    public String getName() {
        return id.toString();
    }

    @Override
    public Map<String, Object> getAttributes() {
        return atributos;
    }

    // Apaga o hash da senha da memória depois da autenticação.
    @Override
    public void eraseCredentials() {
        this.senhaHash = null;
    }
}
