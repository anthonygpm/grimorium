package io.github.anthonygpm.grimorium.auth;

import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.anthonygpm.grimorium.auth.AuthDtos.CadastroRequest;
import io.github.anthonygpm.grimorium.auth.AuthDtos.EstiloDadosRequest;
import io.github.anthonygpm.grimorium.auth.AuthDtos.LoginRequest;
import io.github.anthonygpm.grimorium.auth.AuthDtos.ProvedoresResponse;
import io.github.anthonygpm.grimorium.auth.AuthDtos.UsuarioResponse;
import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;
import io.github.anthonygpm.grimorium.erro.RequisicaoInvalidaException;
import io.github.anthonygpm.grimorium.usuario.EstilosDeDado;
import io.github.anthonygpm.grimorium.usuario.Usuario;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/**
 * Cadastro, login por e-mail/senha e dados do usuário logado.
 * A sessão fica num cookie HttpOnly gerenciado pelo Spring; o front nunca vê token.
 * O logout é POST /api/auth/logout, configurado no SecurityConfig.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final CadastroService cadastroService;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final ObjectProvider<ClientRegistrationRepository> registrosOAuth;
    private final UsuarioRepository usuarios;
    private final SecurityContextHolderStrategy contextos = SecurityContextHolder.getContextHolderStrategy();

    public AuthController(CadastroService cadastroService,
                          AuthenticationManager authenticationManager,
                          SecurityContextRepository securityContextRepository,
                          ObjectProvider<ClientRegistrationRepository> registrosOAuth,
                          UsuarioRepository usuarios) {
        this.usuarios = usuarios;
        this.cadastroService = cadastroService;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.registrosOAuth = registrosOAuth;
    }

    @PostMapping("/cadastro")
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioResponse cadastrar(@Valid @RequestBody CadastroRequest pedido,
                                     HttpServletRequest request, HttpServletResponse response) {
        cadastroService.cadastrar(pedido);
        // Quem acabou de criar a conta já entra logado.
        return autenticar(pedido.email(), pedido.senha(), request, response);
    }

    @PostMapping("/login")
    public UsuarioResponse login(@Valid @RequestBody LoginRequest pedido,
                                 HttpServletRequest request, HttpServletResponse response) {
        return autenticar(pedido.email(), pedido.senha(), request, response);
    }

    @GetMapping("/eu")
    public UsuarioResponse eu(@AuthenticationPrincipal UsuarioPrincipal principal) {
        return UsuarioResponse.de(usuarioDe(principal.getId()));
    }

    /** Estilo dos dados de quem está logado; vale nas rolagens seguintes, em todas as mesas. */
    @PutMapping("/eu/estilo-dados")
    @Transactional
    public UsuarioResponse definirEstiloDados(@AuthenticationPrincipal UsuarioPrincipal principal,
                                              @Valid @RequestBody EstiloDadosRequest pedido) {
        if (!EstilosDeDado.TODOS.contains(pedido.estilo())) {
            throw new RequisicaoInvalidaException("estilo",
                    "Estilo desconhecido. Use um destes: " + String.join(", ", EstilosDeDado.TODOS) + ".");
        }
        Usuario usuario = usuarioDe(principal.getId());
        usuario.definirEstiloDados(pedido.estilo());
        return UsuarioResponse.de(usuario);
    }

    private Usuario usuarioDe(UUID id) {
        return usuarios.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));
    }

    @GetMapping("/provedores")
    public ProvedoresResponse provedores() {
        return new ProvedoresResponse(true, registrosOAuth.getIfAvailable() != null);
    }

    private UsuarioResponse autenticar(String email, String senha,
                                       HttpServletRequest request, HttpServletResponse response) {
        Authentication autenticacao = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(email.trim().toLowerCase(), senha));

        // Troca o id da sessão no login para evitar fixação de sessão.
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }

        var contexto = contextos.createEmptyContext();
        contexto.setAuthentication(autenticacao);
        contextos.setContext(contexto);
        securityContextRepository.saveContext(contexto, request, response);

        return UsuarioResponse.de(usuarioDe(((UsuarioPrincipal) autenticacao.getPrincipal()).getId()));
    }
}
