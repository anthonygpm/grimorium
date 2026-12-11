package io.github.anthonygpm.grimorium.historico;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.erro.AcessoNegadoException;
import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;
import io.github.anthonygpm.grimorium.ficha.FichaRepository;
import io.github.anthonygpm.grimorium.historico.HistoricoFichaDtos.RegistroAlteracaoFichaResponse;
import io.github.anthonygpm.grimorium.mesa.Papel;
import io.github.anthonygpm.grimorium.mesa.Participacao;
import io.github.anthonygpm.grimorium.mesa.ParticipacaoRepository;
import io.github.anthonygpm.grimorium.usuario.Usuario;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;

/**
 * Registra e disponibiliza o histórico de alterações (PV, recursos, valores base e nome)
 * das fichas de uma mesa. Apenas o mestre pode consultar o histórico.
 */
@Service
public class HistoricoFichaService {

    private final RegistroAlteracaoFichaRepository registros;
    private final ParticipacaoRepository participacoes;
    private final FichaRepository fichas;
    private final UsuarioRepository usuarios;

    public HistoricoFichaService(RegistroAlteracaoFichaRepository registros,
                                 ParticipacaoRepository participacoes,
                                 FichaRepository fichas,
                                 UsuarioRepository usuarios) {
        this.registros = registros;
        this.participacoes = participacoes;
        this.fichas = fichas;
        this.usuarios = usuarios;
    }

    @Transactional
    public void registrar(UUID mesaId,
                          UUID fichaId,
                          UUID autorId,
                          TipoAlteracaoFicha tipo,
                          String campo,
                          String valorAnterior,
                          String valorNovo,
                          String detalhe) {
        String autorNome = usuarios.findById(autorId)
                .map(Usuario::getNomeExibicao)
                .orElse("Usuário");

        registros.save(new RegistroAlteracaoFicha(
                mesaId,
                fichaId,
                autorId,
                autorNome,
                tipo,
                campo,
                valorAnterior,
                valorNovo,
                detalhe));
    }

    @Transactional(readOnly = true)
    public List<RegistroAlteracaoFichaResponse> listar(UUID mesaId, UUID fichaId, UUID usuarioId, int limite) {
        Participacao participacao = participacoes.buscarNaMesa(mesaId, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Mesa não encontrada."));

        if (participacao.getPapel() != Papel.MESTRE) {
            throw new AcessoNegadoException("Apenas o mestre pode consultar o histórico de alterações das fichas.");
        }

        fichas.findByIdAndMesaId(fichaId, mesaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Ficha não encontrada."));

        var pagina = PageRequest.of(0, Math.clamp(limite, 1, 200));
        return registros.findByMesaIdAndFichaIdOrderByOcorridoEmDesc(mesaId, fichaId, pagina).stream()
                .map(HistoricoFichaService::respostaDe)
                .toList();
    }

    private static RegistroAlteracaoFichaResponse respostaDe(RegistroAlteracaoFicha r) {
        return new RegistroAlteracaoFichaResponse(
                r.getId(),
                r.getMesaId(),
                r.getFichaId(),
                r.getAutorId(),
                r.getAutorNome(),
                r.getTipo(),
                r.getCampo(),
                r.getValorAnterior(),
                r.getValorNovo(),
                r.getDetalhe(),
                r.getOcorridoEm());
    }
}
