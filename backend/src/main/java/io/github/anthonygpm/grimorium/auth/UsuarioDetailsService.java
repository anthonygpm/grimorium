package io.github.anthonygpm.grimorium.auth;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;

/**
 * Carrega o usuário para o login por e-mail e senha.
 * Contas criadas só pelo Discord não têm senha e não entram por aqui.
 */
@Service
public class UsuarioDetailsService implements UserDetailsService {

    private final UsuarioRepository usuarios;

    public UsuarioDetailsService(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return usuarios.findByEmailIgnoreCase(email)
                .filter(usuario -> usuario.getSenhaHash() != null)
                .map(UsuarioPrincipal::deSenha)
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado"));
    }
}
