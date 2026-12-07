package io.github.anthonygpm.grimorium.auth;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.auth.AuthDtos.CadastroRequest;
import io.github.anthonygpm.grimorium.erro.ConflitoException;
import io.github.anthonygpm.grimorium.usuario.Usuario;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;

@Service
public class CadastroService {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;

    public CadastroService(UsuarioRepository usuarios, PasswordEncoder passwordEncoder) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Usuario cadastrar(CadastroRequest pedido) {
        String email = pedido.email().trim().toLowerCase();
        if (usuarios.existsByEmailIgnoreCase(email)) {
            throw new ConflitoException("Já existe uma conta com esse e-mail.");
        }
        var usuario = Usuario.comSenha(pedido.nomeExibicao().trim(), email, passwordEncoder.encode(pedido.senha()));
        return usuarios.save(usuario);
    }
}
