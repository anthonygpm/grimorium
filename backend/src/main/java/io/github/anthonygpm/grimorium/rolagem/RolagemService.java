package io.github.anthonygpm.grimorium.rolagem;

import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;
import io.github.anthonygpm.grimorium.erro.AcessoNegadoException;
import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;
import io.github.anthonygpm.grimorium.erro.RequisicaoInvalidaException;
import io.github.anthonygpm.grimorium.estado.EstadoFicha;
import io.github.anthonygpm.grimorium.estado.EstadoFichaRepository;
import io.github.anthonygpm.grimorium.ficha.CalculadoraDeFicha;
import io.github.anthonygpm.grimorium.ficha.ChaveDesconhecidaException;
import io.github.anthonygpm.grimorium.mesa.Papel;
import io.github.anthonygpm.grimorium.mesa.Participacao;
import io.github.anthonygpm.grimorium.mesa.ParticipacaoRepository;
import io.github.anthonygpm.grimorium.rolagem.MotorDeRolagem.ResultadoRolagem;
import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.RolagemResponse;
import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.RolarCampoRequest;
import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.RolarExpressaoRequest;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Executa rolagens no servidor, guarda o histórico da mesa e dispara eventos em tempo real.
 */
@Service
public class RolagemService {

    private static final TypeReference<List<GrupoDadosRolados>> LISTA_GRUPOS = new TypeReference<>() {};

    private final RolagemRepository rolagens;
    private final ParticipacaoRepository participacoes;
    private final EstadoFichaRepository estados;
    private final CalculadoraDeFicha calculadora;
    private final MotorDeRolagem motor;
    private final JsonMapper jsonMapper;
    private final ApplicationEventPublisher eventos;

    public RolagemService(RolagemRepository rolagens,
                          ParticipacaoRepository participacoes,
                          EstadoFichaRepository estados,
                          CalculadoraDeFicha calculadora,
                          MotorDeRolagem motor,
                          JsonMapper jsonMapper,
                          ApplicationEventPublisher eventos) {
        this.rolagens = rolagens;
        this.participacoes = participacoes;
        this.estados = estados;
        this.calculadora = calculadora;
        this.motor = motor;
        this.jsonMapper = jsonMapper;
        this.eventos = eventos;
    }

    @Transactional(readOnly = true)
    public List<RolagemResponse> listar(UUID mesaId, UUID usuarioId, int limite) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        var pagina = PageRequest.of(0, Math.clamp(limite, 1, 100));

        List<Rolagem> registros = participacao.getPapel() == Papel.MESTRE
                ? rolagens.findByMesaIdOrderByCriadoEmDesc(mesaId, pagina)
                : rolagens.findByMesaIdAndSecretaFalseOrderByCriadoEmDesc(mesaId, pagina);

        return registros.stream().map(this::respostaDe).toList();
    }

    @Transactional
    public RolagemResponse rolarExpressao(UUID mesaId, UsuarioPrincipal autor, RolarExpressaoRequest pedido) {
        Participacao participacao = exigirParticipacao(mesaId, autor.getId());
        boolean secreta = pedido.ehSecreta();
        validarSegredo(participacao, secreta);

        ResultadoRolagem resultado = motor.rolarExpressao(pedido.expressao(), pedido.modo());
        return registrarEPublicar(
                mesaId,
                autor,
                null,
                null,
                normalizarRotulo(pedido.rotulo()),
                resultado,
                secreta);
    }

    @Transactional
    public RolagemResponse rolarCampo(UUID mesaId, UsuarioPrincipal autor, RolarCampoRequest pedido) {
        Participacao participacao = exigirParticipacao(mesaId, autor.getId());
        boolean secreta = pedido.ehSecreta();
        validarSegredo(participacao, secreta);

        EstadoFicha estado = estados.findById(pedido.fichaId()).orElse(null);
        if (estado != null) {
            if (!estado.getMesaId().equals(mesaId)) {
                throw new RecursoNaoEncontradoException("Ficha não encontrada nesta mesa.");
            }
            if (participacao.getPapel() != Papel.MESTRE && !estado.pertenceA(autor.getId())) {
                throw new AcessoNegadoException("Você só pode rolar com a própria ficha.");
            }
        }

        String chave = pedido.chave().trim();
        int valorCampo;
        try {
            valorCampo = calculadora.calcular(pedido.fichaId()).valor(chave);
        } catch (ChaveDesconhecidaException e) {
            throw new RequisicaoInvalidaException("chave", e.getMessage());
        }

        int bonusExtra = pedido.bonusExtra() != null ? pedido.bonusExtra() : 0;
        long modificadorTotal = (long) valorCampo + bonusExtra;
        if (Math.abs(modificadorTotal) > MotorDeRolagem.MAX_MODIFICADOR) {
            throw new RequisicaoInvalidaException("bonusExtra",
                    "Modificador total deve ficar entre -" + MotorDeRolagem.MAX_MODIFICADOR
                            + " e +" + MotorDeRolagem.MAX_MODIFICADOR + ".");
        }

        ResultadoRolagem resultado = motor.rolarD20ComModificador((int) modificadorTotal, pedido.modo());
        String rotulo = normalizarRotulo(pedido.rotulo());
        if (rotulo == null) {
            rotulo = chave.replace('_', ' ');
        }

        return registrarEPublicar(
                mesaId,
                autor,
                pedido.fichaId(),
                chave,
                rotulo,
                resultado,
                secreta);
    }

    private RolagemResponse registrarEPublicar(UUID mesaId,
                                               UsuarioPrincipal autor,
                                               UUID fichaId,
                                               String chaveCampo,
                                               String rotulo,
                                               ResultadoRolagem resultado,
                                               boolean secreta) {
        String dadosJson = jsonMapper.writeValueAsString(resultado.grupos());
        Rolagem salvo = rolagens.save(new Rolagem(
                mesaId,
                autor.getId(),
                autor.getNomeExibicao(),
                fichaId,
                chaveCampo,
                rotulo,
                resultado.expressaoNormalizada(),
                resultado.modo(),
                OrigemRolagem.SITE,
                dadosJson,
                resultado.modificador(),
                resultado.total(),
                secreta));

        RolagemResponse resposta = respostaDe(salvo, resultado.grupos());
        eventos.publishEvent(new RolagemCriadaEvent(mesaId, autor.getId(), secreta, resposta));
        return resposta;
    }

    private Participacao exigirParticipacao(UUID mesaId, UUID usuarioId) {
        return participacoes.buscarNaMesa(mesaId, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Mesa não encontrada."));
    }

    private static void validarSegredo(Participacao participacao, boolean secreta) {
        if (secreta && participacao.getPapel() != Papel.MESTRE) {
            throw new AcessoNegadoException("Apenas o mestre pode fazer rolagens secretas.");
        }
    }

    private static String normalizarRotulo(String rotulo) {
        if (rotulo == null || rotulo.isBlank()) {
            return null;
        }
        return rotulo.trim();
    }

    private RolagemResponse respostaDe(Rolagem rolagem) {
        List<GrupoDadosRolados> grupos = jsonMapper.readValue(rolagem.getDadosRolados(), LISTA_GRUPOS);
        return respostaDe(rolagem, grupos);
    }

    private RolagemResponse respostaDe(Rolagem rolagem, List<GrupoDadosRolados> grupos) {
        return new RolagemResponse(
                rolagem.getId(),
                rolagem.getMesaId(),
                rolagem.getAutorId(),
                rolagem.getAutorNome(),
                rolagem.getFichaId(),
                rolagem.getChaveCampo(),
                rolagem.getRotulo(),
                rolagem.getExpressao(),
                rolagem.getModo(),
                rolagem.getOrigem(),
                grupos,
                rolagem.getModificador(),
                rolagem.getTotal(),
                rolagem.isSecreta(),
                rolagem.getCriadoEm());
    }
}
