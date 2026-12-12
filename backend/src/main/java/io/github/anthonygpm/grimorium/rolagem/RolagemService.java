package io.github.anthonygpm.grimorium.rolagem;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Supplier;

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
import io.github.anthonygpm.grimorium.estado.EstadoFichaService;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Critico;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.DadoDePavor;
import io.github.anthonygpm.grimorium.sistema.PassosDeDado;
import io.github.anthonygpm.grimorium.ficha.CalculadoraDeFicha;
import io.github.anthonygpm.grimorium.ficha.FichaCalculada;
import io.github.anthonygpm.grimorium.usuario.EstilosDeDado;
import io.github.anthonygpm.grimorium.usuario.Usuario;
import io.github.anthonygpm.grimorium.usuario.UsuarioRepository;
import io.github.anthonygpm.grimorium.ficha.ChaveDesconhecidaException;
import io.github.anthonygpm.grimorium.mesa.Papel;
import io.github.anthonygpm.grimorium.mesa.Participacao;
import io.github.anthonygpm.grimorium.mesa.ParticipacaoRepository;
import io.github.anthonygpm.grimorium.rolagem.MotorDeRolagem.ResultadoRolagem;
import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.AtualizarRolagemRequest;
import io.github.anthonygpm.grimorium.rolagem.RolagemDtos.RegistrarRolagemTtsRequest;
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
    private final UsuarioRepository usuarios;
    private final EstadoFichaService estadoService;

    public RolagemService(RolagemRepository rolagens,
                          ParticipacaoRepository participacoes,
                          EstadoFichaRepository estados,
                          CalculadoraDeFicha calculadora,
                          MotorDeRolagem motor,
                          JsonMapper jsonMapper,
                          ApplicationEventPublisher eventos,
                          UsuarioRepository usuarios,
                          EstadoFichaService estadoService) {
        this.usuarios = usuarios;
        this.estadoService = estadoService;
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
                OrigemRolagem.SITE,
                secreta,
                false);
    }

    @Transactional
    public RolagemResponse rolarCampo(UUID mesaId, UsuarioPrincipal autor, RolarCampoRequest pedido) {
        Participacao participacao = exigirParticipacao(mesaId, autor.getId());
        boolean secreta = pedido.ehSecreta();
        validarSegredo(participacao, secreta);

        CampoResolvido campo = resolverCampo(mesaId, autor, participacao,
                pedido.fichaId(), pedido.chave(), pedido.bonusExtra());

        PavorDoTeste pavor = prepararPavor(mesaId, autor, pedido.fichaId(), campo,
                pedido.controlarPavor(), pedido.abracarPavor());
        ResultadoRolagem teste = campo.expressao()
                .map(expressao -> comContexto(campo, () -> motor.rolarExpressao(expressao, pedido.modo())))
                .orElseGet(() -> motor.rolarD20ComModificador(campo.modificador(), pedido.modo()));
        // Dado de pavor (de quem está com ele): rola junto e anula os menores, ou soma se abraçado.
        ResultadoRolagem resultado = pavor.faces().isEmpty()
                ? teste
                : pavor.abracado()
                        ? motor.rolarPavorComoBonus(teste, pavor.faces().getAsInt())
                        : motor.rolarComPavor(teste, pavor.faces().getAsInt());
        String rotulo = normalizarRotulo(pedido.rotulo());
        if (rotulo == null) {
            rotulo = campo.chave().replace('_', ' ');
        }

        return registrarEPublicar(
                mesaId,
                autor,
                pedido.fichaId(),
                campo.chave(),
                rotulo,
                resultado,
                OrigemRolagem.SITE,
                secreta,
                false,
                concluirTeste(mesaId, autor, pedido.fichaId(), campo, pavor, resultado));
    }

    @Transactional
    public RolagemResponse registrarTts(UUID mesaId, UsuarioPrincipal autor, RegistrarRolagemTtsRequest pedido) {
        Participacao participacao = exigirParticipacao(mesaId, autor.getId());
        boolean secreta = pedido.ehSecreta();
        validarSegredo(participacao, secreta);

        boolean momentoEspecial = pedido.ehMomentoEspecial();
        if (pedido.fichaId() != null) {
            if (pedido.chave() == null || pedido.chave().isBlank()) {
                throw new RequisicaoInvalidaException("chave", "Informe o campo da ficha para esta rolagem.");
            }
            CampoResolvido campo = resolverCampo(mesaId, autor, participacao,
                    pedido.fichaId(), pedido.chave(), pedido.bonusExtra());
            PavorDoTeste pavor = prepararPavor(mesaId, autor, pedido.fichaId(), campo,
                    pedido.controlarPavor(), pedido.abracarPavor());
            // Com dado de pavor, o último valor informado é o dele.
            List<Integer> valores = pedido.valoresDados() == null ? List.of() : pedido.valoresDados();
            boolean comPavor = pavor.faces().isPresent();
            if (comPavor && valores.size() < 2) {
                throw new RequisicaoInvalidaException("valoresDados",
                        "Informe os valores dos dados do teste e, por último, o do dado de pavor.");
            }
            List<Integer> valoresDoTeste = comPavor ? valores.subList(0, valores.size() - 1) : valores;
            ResultadoRolagem teste = campo.expressao()
                    .map(expressao -> comContexto(campo,
                            () -> motor.registrarValoresManuais(expressao, pedido.modo(), valoresDoTeste)))
                    .orElseGet(() -> motor.registrarD20Manual(
                            campo.modificador(), pedido.modo(), valoresDoTeste));
            ResultadoRolagem resultado = !comPavor
                    ? teste
                    : pavor.abracado()
                            ? motor.aplicarPavorComoBonus(teste, pavor.faces().getAsInt(), valores.getLast())
                            : motor.aplicarPavor(teste, pavor.faces().getAsInt(), valores.getLast());
            String rotulo = normalizarRotulo(pedido.rotulo());
            if (rotulo == null) {
                rotulo = campo.chave().replace('_', ' ');
            }
            return registrarEPublicar(
                    mesaId,
                    autor,
                    pedido.fichaId(),
                    campo.chave(),
                    rotulo,
                    resultado,
                    OrigemRolagem.TTS,
                    secreta,
                    momentoEspecial,
                    concluirTeste(mesaId, autor, pedido.fichaId(), campo, pavor, resultado));
        }

        if (pedido.expressao() == null || pedido.expressao().isBlank()) {
            throw new RequisicaoInvalidaException("expressao",
                    "Informe uma expressão de dados ou selecione um campo da ficha.");
        }
        ResultadoRolagem resultado = motor.registrarValoresManuais(
                pedido.expressao(), pedido.modo(), pedido.valoresDados());
        return registrarEPublicar(
                mesaId,
                autor,
                null,
                null,
                normalizarRotulo(pedido.rotulo()),
                resultado,
                OrigemRolagem.TTS,
                secreta,
                momentoEspecial);
    }

    @Transactional
    public RolagemResponse atualizar(UUID mesaId,
                                     UUID rolagemId,
                                     UUID usuarioId,
                                     AtualizarRolagemRequest pedido) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        if (participacao.getPapel() != Papel.MESTRE) {
            throw new AcessoNegadoException("Apenas o mestre pode editar rolagens.");
        }

        Rolagem rolagem = rolagens.findById(rolagemId)
                .filter(r -> r.getMesaId().equals(mesaId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Rolagem não encontrada."));

        String dadosJson = rolagem.getDadosRolados();
        int total = rolagem.getTotal();
        List<GrupoDadosRolados> grupos = null;

        if (pedido.valoresDados() != null) {
            if (rolagem.getOrigem() != OrigemRolagem.TTS) {
                throw new RequisicaoInvalidaException("valoresDados",
                        "Apenas rolagens do TTS podem ter os valores dos dados alterados.");
            }
            List<GrupoDadosRolados> anteriores = jsonMapper.readValue(rolagem.getDadosRolados(), LISTA_GRUPOS);
            Optional<GrupoDadosRolados> pavor = anteriores.stream().filter(GrupoDadosRolados::pavor).findFirst();
            List<Integer> valores = pedido.valoresDados();
            if (pavor.isPresent() && valores.size() < 2) {
                throw new RequisicaoInvalidaException("valoresDados",
                        "Informe os valores dos dados do teste e, por último, o do dado de pavor.");
            }
            ResultadoRolagem recalculado = motor.registrarValoresManuais(rolagem.getExpressao(), rolagem.getModo(),
                    pavor.isPresent() ? valores.subList(0, valores.size() - 1) : valores);
            if (pavor.isPresent()) {
                recalculado = rolagem.isPavorAbracado()
                        ? motor.aplicarPavorComoBonus(recalculado, pavor.get().lados(), valores.getLast())
                        : motor.aplicarPavor(recalculado, pavor.get().lados(), valores.getLast());
            }
            grupos = recalculado.grupos();
            dadosJson = jsonMapper.writeValueAsString(grupos);
            total = recalculado.total();
            if (ehTeste(mesaId, rolagem, pavor.isPresent())) {
                Critico regra = calculadora.definicaoDaMesa(mesaId).map(DefinicaoSistema::critico).orElse(null);
                rolagem.definirCritico(Criticos.avaliar(regra, grupos));
            }
        }

        String novoRotulo = pedido.rotulo() != null ? normalizarRotulo(pedido.rotulo()) : rolagem.getRotulo();
        boolean novoMomentoEspecial = pedido.momentoEspecial() != null
                ? pedido.momentoEspecial()
                : rolagem.isMomentoEspecial();

        rolagem.atualizar(novoRotulo, dadosJson, total, novoMomentoEspecial);
        Rolagem salva = rolagens.save(rolagem);

        RolagemResponse resposta = grupos != null ? respostaDe(salva, grupos) : respostaDe(salva);
        eventos.publishEvent(new RolagemAtualizadaEvent(mesaId, salva.getAutorId(), salva.isSecreta(), resposta));
        return resposta;
    }

    @Transactional
    public void remover(UUID mesaId, UUID rolagemId, UUID usuarioId) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        if (participacao.getPapel() != Papel.MESTRE) {
            throw new AcessoNegadoException("Apenas o mestre pode remover rolagens.");
        }

        Rolagem rolagem = rolagens.findById(rolagemId)
                .filter(r -> r.getMesaId().equals(mesaId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Rolagem não encontrada."));

        rolagens.delete(rolagem);
        eventos.publishEvent(new RolagemRemovidaEvent(mesaId, rolagem.getAutorId(), rolagem.isSecreta(), rolagem.getId()));
    }

    /**
     * @param modificador valor do campo + bônus extra, para a rolagem padrão (1d20 + modificador)
     * @param expressao rolagem declarada pelo sistema, já com os valores da ficha e o bônus extra
     * @param teste     a rolagem é um teste: pavor e críticos valem
     * @param pavor     faces do dado de pavor de quem está com ele (só em testes)
     * @param regraDoPavor dado de pavor do sistema, se houver
     * @param critico   críticos do sistema, se houver
     */
    private record CampoResolvido(String chave, int modificador, Optional<String> expressao, boolean teste,
                                  OptionalInt pavor, DadoDePavor regraDoPavor, Critico critico) {
    }

    /** O dado de pavor deste teste, já com o controle aplicado. */
    private record PavorDoTeste(OptionalInt faces, int passos, boolean abracado) {
        static final PavorDoTeste NENHUM = new PavorDoTeste(OptionalInt.empty(), 0, false);
    }

    /** O que o teste rendeu além do total: crítico e o que o pavor fez. */
    private record DesfechoDoTeste(String critico, int pavorPassos, boolean pavorAbracado, boolean pavorVencido) {
        static final DesfechoDoTeste NENHUM = new DesfechoDoTeste(null, 0, false, false);
    }

    /**
     * Controlar o Pavor (gasta o recurso por passo, até d4) ou Abraçar o Pavor (gasta o recurso
     * e o dado vira dado bônus). Vale só neste teste; o dado do personagem não muda.
     */
    private PavorDoTeste prepararPavor(UUID mesaId, UsuarioPrincipal autor, UUID fichaId, CampoResolvido campo,
                                       Integer controlarInformado, Boolean abracarInformado) {
        int passos = controlarInformado == null ? 0 : controlarInformado;
        boolean abracar = Boolean.TRUE.equals(abracarInformado);
        if (campo.pavor().isEmpty()) {
            if (passos > 0 || abracar) {
                throw new RequisicaoInvalidaException("controlarPavor",
                        "Este teste não tem dado de pavor para controlar ou abraçar.");
            }
            return PavorDoTeste.NENHUM;
        }
        int faces = campo.pavor().getAsInt();
        if (passos == 0 && !abracar) {
            return new PavorDoTeste(campo.pavor(), 0, false);
        }
        if (passos > 0 && abracar) {
            throw new RequisicaoInvalidaException("controlarPavor", "Escolha controlar ou abraçar o pavor, não os dois.");
        }
        DadoDePavor regra = campo.regraDoPavor();
        if (regra.recurso() == null) {
            throw new RequisicaoInvalidaException("controlarPavor",
                    "O sistema desta mesa não diz qual recurso controla o pavor.");
        }
        if (abracar) {
            estadoService.gastarRecurso(mesaId, fichaId, autor.getId(), regra.recurso(), regra.custoDeAbracar(),
                    "Abraçar o pavor");
            return new PavorDoTeste(campo.pavor(), 0, true);
        }
        if (passos > PassosDeDado.passosAteOMinimo(faces)) {
            throw new RequisicaoInvalidaException("controlarPavor", "O dado de pavor d" + faces
                    + " desce no máximo " + PassosDeDado.passosAteOMinimo(faces) + " passo(s), até d4.");
        }
        estadoService.gastarRecurso(mesaId, fichaId, autor.getId(), regra.recurso(),
                passos * regra.custoDeControlar(), "Controlar o pavor");
        return new PavorDoTeste(OptionalInt.of(PassosDeDado.reduzir(faces, passos)), passos, false);
    }

    /** Crítico do teste e, se o dado de pavor saiu 1, o fim do efeito de medo. */
    private DesfechoDoTeste concluirTeste(UUID mesaId, UsuarioPrincipal autor, UUID fichaId, CampoResolvido campo,
                                          PavorDoTeste pavor, ResultadoRolagem resultado) {
        if (!campo.teste()) {
            return DesfechoDoTeste.NENHUM;
        }
        boolean vencido = !pavor.abracado() && resultado.grupos().stream()
                .anyMatch(g -> g.pavor() && g.valores().contains(1));
        if (vencido) {
            estadoService.vencerPavor(mesaId, fichaId, autor.getId());
        }
        return new DesfechoDoTeste(Criticos.avaliar(campo.critico(), resultado.grupos()),
                pavor.passos(), pavor.abracado(), vencido);
    }

    /** Ao editar uma rolagem do TTS: ela era um teste (tinha pavor, crítico ou é de um campo de teste)? */
    private boolean ehTeste(UUID mesaId, Rolagem rolagem, boolean tinhaPavor) {
        if (tinhaPavor || rolagem.getCritico() != null) {
            return true;
        }
        if (rolagem.getFichaId() == null || rolagem.getChaveCampo() == null) {
            return false;
        }
        try {
            return calculadora.calcular(rolagem.getFichaId()).ehTeste(rolagem.getChaveCampo());
        } catch (RecursoNaoEncontradoException e) {
            return false;
        }
    }

    /** Erro na expressão declarada pelo sistema: diz qual campo e como ela ficou com os valores da ficha. */
    private static ResultadoRolagem comContexto(CampoResolvido campo, Supplier<ResultadoRolagem> rolagem) {
        try {
            return rolagem.get();
        } catch (RequisicaoInvalidaException e) {
            throw new RequisicaoInvalidaException("chave", "A rolagem de \"" + campo.chave() + "\" ficou \""
                    + campo.expressao().orElse("") + "\" com os valores desta ficha. " + e.getMessage());
        }
    }

    private CampoResolvido resolverCampo(UUID mesaId,
                                         UsuarioPrincipal autor,
                                         Participacao participacao,
                                         UUID fichaId,
                                         String chaveBruta,
                                         Integer bonusExtraInformado) {
        EstadoFicha estado = estados.findById(fichaId)
                .filter(e -> e.getMesaId().equals(mesaId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Ficha não encontrada nesta mesa."));
        if (participacao.getPapel() != Papel.MESTRE && !estado.pertenceA(autor.getId())) {
            throw new AcessoNegadoException("Você só pode rolar com a própria ficha.");
        }

        String chave = chaveBruta.trim();
        int valorCampo;
        FichaCalculada calculada = calculadora.calcular(fichaId);
        try {
            valorCampo = calculada.valor(chave);
        } catch (ChaveDesconhecidaException e) {
            throw new RequisicaoInvalidaException("chave", e.getMessage());
        }

        int bonusExtra = bonusExtraInformado != null ? bonusExtraInformado : 0;
        Optional<String> expressao = calculada.expressaoDeRolagem(chave).map(declarada -> bonusExtra == 0
                ? declarada
                : declarada + (bonusExtra > 0 ? "+" : "") + bonusExtra);
        if (expressao.isPresent()) {
            if (Math.abs(bonusExtra) > MotorDeRolagem.MAX_MODIFICADOR) {
                throw new RequisicaoInvalidaException("bonusExtra",
                        "Bônus extra deve ficar entre -" + MotorDeRolagem.MAX_MODIFICADOR
                                + " e +" + MotorDeRolagem.MAX_MODIFICADOR + ".");
            }
            return comRegras(mesaId, estado, chave, bonusExtra, expressao, calculada.ehTeste(chave));
        }
        long modificadorTotal = (long) valorCampo + bonusExtra;
        if (Math.abs(modificadorTotal) > MotorDeRolagem.MAX_MODIFICADOR) {
            throw new RequisicaoInvalidaException("bonusExtra",
                    "Modificador total deve ficar entre -" + MotorDeRolagem.MAX_MODIFICADOR
                            + " e +" + MotorDeRolagem.MAX_MODIFICADOR + ".");
        }
        return comRegras(mesaId, estado, chave, (int) modificadorTotal, Optional.empty(), calculada.ehTeste(chave));
    }

    private CampoResolvido comRegras(UUID mesaId, EstadoFicha estado, String chave, int modificador,
                                     Optional<String> expressao, boolean teste) {
        Optional<DefinicaoSistema> definicao = teste ? calculadora.definicaoDaMesa(mesaId) : Optional.empty();
        DadoDePavor regraDoPavor = definicao.map(DefinicaoSistema::dadoDePavor).orElse(null);
        Critico critico = definicao.map(DefinicaoSistema::critico).orElse(null);
        OptionalInt pavor = regraDoPavor != null && estado.getDadoDePavor() != null
                ? OptionalInt.of(estado.getDadoDePavor())
                : OptionalInt.empty();
        return new CampoResolvido(chave, modificador, expressao, teste, pavor, regraDoPavor, critico);
    }

    private RolagemResponse registrarEPublicar(UUID mesaId,
                                               UsuarioPrincipal autor,
                                               UUID fichaId,
                                               String chaveCampo,
                                               String rotulo,
                                               ResultadoRolagem resultado,
                                               OrigemRolagem origem,
                                               boolean secreta,
                                               boolean momentoEspecial) {
        return registrarEPublicar(mesaId, autor, fichaId, chaveCampo, rotulo, resultado, origem, secreta,
                momentoEspecial, DesfechoDoTeste.NENHUM);
    }

    private RolagemResponse registrarEPublicar(UUID mesaId,
                                               UsuarioPrincipal autor,
                                               UUID fichaId,
                                               String chaveCampo,
                                               String rotulo,
                                               ResultadoRolagem resultado,
                                               OrigemRolagem origem,
                                               boolean secreta,
                                               boolean momentoEspecial,
                                               DesfechoDoTeste desfecho) {
        String dadosJson = jsonMapper.writeValueAsString(resultado.grupos());
        Rolagem nova = new Rolagem(
                mesaId,
                autor.getId(),
                autor.getNomeExibicao(),
                fichaId,
                chaveCampo,
                rotulo,
                resultado.expressaoNormalizada(),
                resultado.modo(),
                origem,
                dadosJson,
                resultado.modificador(),
                resultado.total(),
                secreta,
                momentoEspecial);
        nova.definirEstiloDoAutor(usuarios.findById(autor.getId())
                .map(Usuario::getEstiloDados)
                .orElse(EstilosDeDado.PADRAO));
        nova.definirCritico(desfecho.critico());
        nova.definirPavor(desfecho.pavorPassos(), desfecho.pavorAbracado(), desfecho.pavorVencido());
        Rolagem salvo = rolagens.save(nova);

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
                rolagem.getAutorEstiloDados(),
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
                rolagem.isMomentoEspecial(),
                rolagem.getCriadoEm(),
                rolagem.getCritico(),
                rolagem.getPavorPassos(),
                rolagem.isPavorAbracado(),
                rolagem.isPavorVencido());
    }
}
