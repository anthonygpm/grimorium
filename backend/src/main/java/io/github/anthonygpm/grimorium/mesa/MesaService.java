package io.github.anthonygpm.grimorium.mesa;

import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.erro.AcessoNegadoException;
import io.github.anthonygpm.grimorium.erro.ConflitoException;
import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;
import io.github.anthonygpm.grimorium.erro.RequisicaoInvalidaException;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.CriarMesaRequest;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.MesaDetalheResponse;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.MesaResumoResponse;
import io.github.anthonygpm.grimorium.mesa.MesaDtos.ParticipanteResponse;
import io.github.anthonygpm.grimorium.sistema.SistemaService;
import io.github.anthonygpm.grimorium.usuario.Usuario;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;

@Service
public class MesaService {

    private final MesaRepository mesas;
    private final ParticipacaoRepository participacoes;
    private final UsuarioRepository usuarios;
    private final SistemaService sistemas;
    private final ApplicationEventPublisher eventos;

    public MesaService(MesaRepository mesas, ParticipacaoRepository participacoes, UsuarioRepository usuarios,
                       SistemaService sistemas, ApplicationEventPublisher eventos) {
        this.mesas = mesas;
        this.participacoes = participacoes;
        this.usuarios = usuarios;
        this.sistemas = sistemas;
        this.eventos = eventos;
    }

    /**
     * Cria uma mesa e registra o criador como seu único mestre.
     */
    @Transactional
    public MesaDetalheResponse criar(UUID usuarioId, CriarMesaRequest pedido) {
        Usuario criador = usuarios.findById(usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        var sistema = sistemas.buscar(pedido.sistema())
                .orElseThrow(() -> new RequisicaoInvalidaException("sistema",
                        "Sistema \"" + pedido.sistema() + "\" não encontrado."));
        if (sistema.isArquivado()) {
            throw new RequisicaoInvalidaException("sistema",
                    "O sistema \"" + sistema.getNome() + "\" está arquivado e não pode ser usado em mesa nova.");
        }
        Mesa mesa = mesas.save(new Mesa(pedido.nome().trim(), pedido.sistema()));
        Participacao mestre = participacoes.save(new Participacao(mesa, criador, Papel.MESTRE));

        return new MesaDetalheResponse(
                mesa.getId(),
                mesa.getNome(),
                mesa.getSistemaSlug(),
                mestre.getPapel(),
                mesa.getCriadoEm(),
                List.of(new ParticipanteResponse(
                        criador.getId(),
                        criador.getNomeExibicao(),
                        mestre.getPapel(),
                        mestre.getEntrouEm())));
    }

    @Transactional(readOnly = true)
    public List<MesaResumoResponse> listarDoUsuario(UUID usuarioId) {
        return participacoes.listarDoUsuario(usuarioId).stream()
                .map(MesaResumoResponse::de)
                .toList();
    }

    @Transactional(readOnly = true)
    public MesaDetalheResponse ver(UUID mesaId, UUID usuarioId) {
        Participacao minhaParticipacao = participacoes.buscarNaMesa(mesaId, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Mesa não encontrada."));

        Mesa mesa = minhaParticipacao.getMesa();
        List<ParticipanteResponse> participantes = participacoes.listarParticipantesDaMesa(mesaId).stream()
                .map(ParticipanteResponse::de)
                .toList();

        return new MesaDetalheResponse(
                mesa.getId(),
                mesa.getNome(),
                mesa.getSistemaSlug(),
                minhaParticipacao.getPapel(),
                mesa.getCriadoEm(),
                participantes);
    }

    /** Remove um jogador da mesa; apenas o mestre da mesa pode executar. */
    @Transactional
    public void removerParticipante(UUID mesaId, UUID solicitanteId, UUID alvoUsuarioId) {
        exigirMestre(mesaId, solicitanteId);

        Participacao alvo = participacoes.buscarNaMesa(mesaId, alvoUsuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Participante não encontrado na mesa."));

        if (alvo.getPapel() == Papel.MESTRE) {
            throw new ConflitoException("O mestre não pode ser removido da mesa.");
        }
        participacoes.delete(alvo);
        eventos.publishEvent(new ParticipanteRemovidoEvent(mesaId, alvoUsuarioId));
    }

    /**
     * Exclui a mesa de vez, com tudo o que há nela; apenas o mestre pode executar.
     * Quem estiver com a mesa aberta recebe o aviso e é levado de volta à lista.
     */
    @Transactional
    public void excluir(UUID mesaId, UUID solicitanteId) {
        Participacao mestre = exigirMestre(mesaId, solicitanteId);
        String nome = mestre.getMesa().getNome();
        List<UUID> outros = participacoes.listarParticipantesDaMesa(mesaId).stream()
                .map(p -> p.getUsuario().getId())
                .filter(id -> !id.equals(solicitanteId))
                .toList();
        mesas.apagar(mesaId);
        eventos.publishEvent(new MesaExcluidaEvent(mesaId, nome, outros));
    }

    Participacao exigirMestre(UUID mesaId, UUID usuarioId) {
        Participacao participacao = participacoes.buscarNaMesa(mesaId, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Mesa não encontrada."));
        if (participacao.getPapel() != Papel.MESTRE) {
            throw new AcessoNegadoException("Apenas o mestre da mesa pode realizar esta ação.");
        }
        return participacao;
    }
}
