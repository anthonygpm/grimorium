package io.github.anthonygpm.grimorium.mesa;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.ConvitePublicoResponse;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.ConviteResponse;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.MesaDetalheResponse;
import io.github.anthonygpm.grimorium.usuario.Usuario;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;

/**
 * Gerencia links de convite de uma mesa e a entrada de jogadores por token.
 */
@Service
public class ConviteService {

    private static final int TAMANHO_TOKEN_BYTES = 24;

    private final ConviteRepository convites;
    private final ParticipacaoRepository participacoes;
    private final UsuarioRepository usuarios;
    private final MesaService mesaService;
    private final SecureRandom random = new SecureRandom();

    public ConviteService(ConviteRepository convites,
                          ParticipacaoRepository participacoes,
                          UsuarioRepository usuarios,
                          MesaService mesaService) {
        this.convites = convites;
        this.participacoes = participacoes;
        this.usuarios = usuarios;
        this.mesaService = mesaService;
    }

    @Transactional(readOnly = true)
    public ConviteResponse obterAtivo(UUID mesaId, UUID usuarioId) {
        mesaService.exigirMestre(mesaId, usuarioId);
        return convites.findByMesaIdAndRevogadoEmIsNull(mesaId)
                .map(ConviteResponse::ativo)
                .orElseGet(ConviteResponse::inativo);
    }

    @Transactional
    public ConviteResponse gerar(UUID mesaId, UUID usuarioId) {
        Participacao mestre = mesaService.exigirMestre(mesaId, usuarioId);
        convites.findByMesaIdAndRevogadoEmIsNull(mesaId).ifPresent(anterior -> {
            anterior.revogar();
            // Garante o UPDATE antes do INSERT para respeitar o índice único parcial.
            convites.saveAndFlush(anterior);
        });
        Convite novo = convites.save(new Convite(mestre.getMesa(), gerarToken()));
        return ConviteResponse.ativo(novo);
    }

    @Transactional
    public void revogar(UUID mesaId, UUID usuarioId) {
        mesaService.exigirMestre(mesaId, usuarioId);
        convites.findByMesaIdAndRevogadoEmIsNull(mesaId).ifPresent(Convite::revogar);
    }

    @Transactional(readOnly = true)
    public ConvitePublicoResponse verPublico(String token) {
        Convite convite = convites.buscarAtivoPorToken(token)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Convite inválido ou revogado."));
        Mesa mesa = convite.getMesa();
        return new ConvitePublicoResponse(mesa.getNome(), mesa.getSistemaSlug());
    }

    @Transactional
    public MesaDetalheResponse entrar(String token, UUID usuarioId) {
        Convite convite = convites.buscarAtivoPorToken(token)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Convite inválido ou revogado."));
        Mesa mesa = convite.getMesa();

        if (participacoes.buscarNaMesa(mesa.getId(), usuarioId).isEmpty()) {
            Usuario usuario = usuarios.findById(usuarioId)
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));
            participacoes.save(new Participacao(mesa, usuario, Papel.JOGADOR));
        }
        return mesaService.ver(mesa.getId(), usuarioId);
    }

    private String gerarToken() {
        byte[] bytes = new byte[TAMANHO_TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
