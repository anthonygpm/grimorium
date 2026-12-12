package io.github.anthonygpm.grimorium.ficha;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import io.github.anthonygpm.grimorium.erro.AcessoNegadoException;
import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;
import io.github.anthonygpm.grimorium.erro.RequisicaoInvalidaException;
import io.github.anthonygpm.grimorium.estado.EstadoFichaService;
import io.github.anthonygpm.grimorium.ficha.FichaDtos.AtualizarFichaRequest;
import io.github.anthonygpm.grimorium.ficha.FichaDtos.CriarFichaRequest;
import io.github.anthonygpm.grimorium.ficha.FichaDtos.FichaResponse;
import io.github.anthonygpm.grimorium.historico.HistoricoFichaService;
import io.github.anthonygpm.grimorium.historico.TipoAlteracaoFicha;
import io.github.anthonygpm.grimorium.imagem.FormatoDeImagem;
import io.github.anthonygpm.grimorium.mesa.Papel;
import io.github.anthonygpm.grimorium.mesa.Participacao;
import io.github.anthonygpm.grimorium.mesa.ParticipacaoRepository;
import io.github.anthonygpm.grimorium.realtime.PublicadorDaMesa;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema;
import tools.jackson.databind.json.JsonMapper;

/**
 * Criação, edição e leitura de fichas.
 *
 * <p>Permissões:
 * <ul>
 *   <li>Jogador cria e edita só a própria ficha; vê as fichas dos jogadores da mesa, mas não as de NPC.</li>
 *   <li>Mestre cria NPCs (sem dono) e fichas para jogadores da mesa, edita e vê qualquer ficha.</li>
 *   <li>Quem não participa da mesa recebe 404, como no resto da API.</li>
 * </ul>
 *
 * <p>Toda ficha nasce com o estado ao vivo (PV cheio), para a mesa poder usá-la na hora.
 */
@Service
public class FichaService {

    private final FichaRepository fichas;
    private final ParticipacaoRepository participacoes;
    private final CalculadoraDeFichaPersistida calculadora;
    private final AvaliadorDeFicha avaliador;
    private final EstadoFichaService estados;
    private final JsonMapper jsonMapper;
    private final HistoricoFichaService historico;
    private final FotoFichaRepository fotos;
    private final ApplicationEventPublisher eventos;
    private final PublicadorDaMesa publicador;

    /** Evento da mesa ao vivo quando uma ficha é excluída (dados: {@code {"fichaId": ...}}). */
    public static final String EVENTO_FICHA_REMOVIDA = "FICHA_REMOVIDA";

    public FichaService(FichaRepository fichas, ParticipacaoRepository participacoes,
                        CalculadoraDeFichaPersistida calculadora, AvaliadorDeFicha avaliador,
                        EstadoFichaService estados, JsonMapper jsonMapper,
                        HistoricoFichaService historico, FotoFichaRepository fotos,
                        ApplicationEventPublisher eventos, PublicadorDaMesa publicador) {
        this.fotos = fotos;
        this.eventos = eventos;
        this.publicador = publicador;
        this.fichas = fichas;
        this.participacoes = participacoes;
        this.calculadora = calculadora;
        this.avaliador = avaliador;
        this.estados = estados;
        this.jsonMapper = jsonMapper;
        this.historico = historico;
    }

    @Transactional
    public FichaResponse criar(UUID mesaId, UUID usuarioId, CriarFichaRequest pedido) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        UUID donoId = resolverDono(mesaId, usuarioId, participacao, pedido.donoId());
        Map<String, Object> valores = validar(mesaId, pedido.valoresBase());

        Ficha ficha = fichas.save(new Ficha(mesaId, donoId, pedido.nome().trim(), jsonMapper.writeValueAsString(valores)));
        estados.criarParaFicha(ficha.getId(), mesaId, donoId, ficha.getNome());
        // Ficha a partir de um personagem pronto: nasce com a foto dele.
        if (pedido.personagem() != null) {
            var pronto = calculadora.definicaoDoSistemaDaMesa(mesaId).personagem(pedido.personagem())
                    .orElseThrow(() -> new RequisicaoInvalidaException("personagem",
                            "O sistema desta mesa não tem o personagem pronto \"" + pedido.personagem() + "\"."));
            FormatoDeImagem.deDataUrl(pronto.foto()).ifPresent(foto -> salvarFoto(ficha, foto));
        }
        historico.registrar(mesaId, ficha.getId(), usuarioId, TipoAlteracaoFicha.FICHA,
                "ficha", null, ficha.getNome(), "Ficha criada");
        return resposta(ficha);
    }

    @Transactional
    public FichaResponse atualizar(UUID mesaId, UUID fichaId, UUID usuarioId, AtualizarFichaRequest pedido) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        Ficha ficha = buscarVisivel(mesaId, fichaId, usuarioId, participacao);
        if (participacao.getPapel() != Papel.MESTRE && !ficha.pertenceA(usuarioId)) {
            throw new AcessoNegadoException("Você só pode editar a própria ficha.");
        }
        String nomeAntes = ficha.getNome();
        Map<String, Object> valoresAntes = calculadora.lerValoresBase(ficha.getValoresBase());
        Map<String, Object> valores = validar(mesaId, pedido.valoresBase());

        ficha.atualizar(pedido.nome().trim(), jsonMapper.writeValueAsString(valores));
        fichas.save(ficha);
        // O estado ao vivo republica com os novos máximos (PV, recursos) e o nome atualizado.
        estados.aoAlterarFicha(fichaId, mesaId, ficha.getNome());

        if (!nomeAntes.equals(ficha.getNome())) {
            historico.registrar(mesaId, fichaId, usuarioId, TipoAlteracaoFicha.FICHA,
                    "nome", nomeAntes, ficha.getNome(), "Nome alterado");
        }
        Set<String> chaves = new TreeSet<>(valoresAntes.keySet());
        chaves.addAll(valores.keySet());
        for (String chave : chaves) {
            Object antes = valoresAntes.get(chave);
            Object depois = valores.get(chave);
            if (!Objects.equals(antes, depois)) {
                historico.registrar(mesaId, fichaId, usuarioId, TipoAlteracaoFicha.VALOR_BASE,
                        chave, formatarValor(antes), formatarValor(depois), "Valor base alterado");
            }
        }
        return resposta(ficha);
    }

    private static String formatarValor(Object valor) {
        return valor == null ? null : String.valueOf(valor);
    }

    /**
     * Calcula os valores de uma ficha sem salvar nada: a tela usa isso para mostrar
     * modificadores e perícias enquanto o jogador edita. O front nunca recalcula regra.
     */
    @Transactional(readOnly = true)
    public Map<String, Integer> preVisualizar(UUID mesaId, UUID usuarioId, Map<String, Object> valoresBase) {
        exigirParticipacao(mesaId, usuarioId);
        Map<String, Object> valores = validar(mesaId, valoresBase);
        return avaliador.avaliar(UUID.randomUUID(), calculadora.definicaoDoSistemaDaMesa(mesaId), valores).todos();
    }

    @Transactional(readOnly = true)
    public FichaResponse ver(UUID mesaId, UUID fichaId, UUID usuarioId) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        return resposta(buscarVisivel(mesaId, fichaId, usuarioId, participacao));
    }

    @Transactional(readOnly = true)
    public List<FichaResponse> listar(UUID mesaId, UUID usuarioId) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        boolean mestre = participacao.getPapel() == Papel.MESTRE;
        return fichas.findByMesaIdOrderByNomeAsc(mesaId).stream()
                .filter(ficha -> mestre || !ficha.ehNpc())
                .map(this::resposta)
                .toList();
    }

    private Ficha buscarVisivel(UUID mesaId, UUID fichaId, UUID usuarioId, Participacao participacao) {
        Ficha ficha = fichas.findByIdAndMesaId(fichaId, mesaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Ficha não encontrada."));
        // NPC é informação do mestre: para jogadores, é como se não existisse.
        if (ficha.ehNpc() && participacao.getPapel() != Papel.MESTRE) {
            throw new RecursoNaoEncontradoException("Ficha não encontrada.");
        }
        return ficha;
    }

    /**
     * Confere que todo valor informado é um campo do sistema e do tipo certo, e que a ficha
     * é calculável. Valores fora de min/max passam: o aviso é da #13.
     */
    private Map<String, Object> validar(UUID mesaId, Map<String, Object> informados) {
        Map<String, Object> valores = informados == null ? Map.of() : informados;
        DefinicaoSistema sistema = calculadora.definicaoDoSistemaDaMesa(mesaId);

        Set<String> campos = sistema.campos().stream().map(DefinicaoSistema.Campo::chave).collect(Collectors.toSet());
        List<String> desconhecidos = valores.keySet().stream().filter(chave -> !campos.contains(chave)).sorted().toList();
        if (!desconhecidos.isEmpty()) {
            throw new RequisicaoInvalidaException("valoresBase",
                    "Campos que não existem no sistema da mesa: " + String.join(", ", desconhecidos) + ".");
        }
        // Lança ValorBaseInvalidoException (tipo errado) ou ErroDeCalculoException, ambos viram 400.
        avaliador.avaliar(UUID.randomUUID(), sistema, valores);
        return new LinkedHashMap<>(valores);
    }

    /** Troca a foto do personagem (no lugar das letras). Mesma regra de editar a ficha. */
    @Transactional
    public FichaResponse definirFoto(UUID mesaId, UUID fichaId, UUID usuarioId, byte[] dados) {
        Ficha ficha = carregarEditavel(mesaId, fichaId, usuarioId);
        if (dados == null || dados.length == 0) {
            throw new RequisicaoInvalidaException("foto", "Envie uma imagem.");
        }
        if (dados.length > FormatoDeImagem.TAMANHO_MAXIMO) {
            throw new RequisicaoInvalidaException("foto", "A imagem passa de 512 KB.");
        }
        if (FormatoDeImagem.tipoDe(dados).isEmpty()) {
            throw new RequisicaoInvalidaException("foto", "Use uma imagem PNG, JPEG ou WebP.");
        }
        salvarFoto(ficha, dados);
        return resposta(ficha);
    }

    /** Volta às letras. */
    @Transactional
    public FichaResponse removerFoto(UUID mesaId, UUID fichaId, UUID usuarioId) {
        Ficha ficha = carregarEditavel(mesaId, fichaId, usuarioId);
        fotos.deleteById(fichaId);
        ficha.definirFotoVersao(null);
        fichas.save(ficha);
        estados.aoTrocarFoto(fichaId, mesaId, null);
        return resposta(ficha);
    }

    /** A foto, para quem vê a ficha (NPC só o mestre). */
    @Transactional(readOnly = true)
    public FotoFicha foto(UUID mesaId, UUID fichaId, UUID usuarioId) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        buscarVisivel(mesaId, fichaId, usuarioId, participacao);
        return fotos.findById(fichaId).orElseThrow(() -> new RecursoNaoEncontradoException("Esta ficha não tem foto."));
    }

    private Ficha carregarEditavel(UUID mesaId, UUID fichaId, UUID usuarioId) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        Ficha ficha = buscarVisivel(mesaId, fichaId, usuarioId, participacao);
        if (participacao.getPapel() != Papel.MESTRE && !ficha.pertenceA(usuarioId)) {
            throw new AcessoNegadoException("Você só pode mudar a foto da própria ficha.");
        }
        return ficha;
    }

    private void salvarFoto(Ficha ficha, byte[] dados) {
        String tipo = FormatoDeImagem.tipoDe(dados).orElseThrow();
        FotoFicha foto = fotos.findById(ficha.getId()).orElse(null);
        if (foto == null) {
            foto = new FotoFicha(ficha.getId(), tipo, dados);
        } else {
            foto.substituir(tipo, dados);
        }
        fotos.save(foto);
        long versao = System.currentTimeMillis();
        ficha.definirFotoVersao(versao);
        fichas.save(ficha);
        estados.aoTrocarFoto(ficha.getId(), ficha.getMesaId(), versao);
    }

    /**
     * Exclui a ficha por engano ou de vez. O mestre exclui qualquer uma; o jogador, só a própria.
     * Saem junto o estado ao vivo, o histórico de alterações (cascata no banco) e o combatente no
     * encontro ativo; as rolagens ficam no histórico da mesa, com o nome que tinham.
     */
    @Transactional
    public void excluir(UUID mesaId, UUID fichaId, UUID usuarioId) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        Ficha ficha = buscarVisivel(mesaId, fichaId, usuarioId, participacao);
        if (participacao.getPapel() != Papel.MESTRE && !ficha.pertenceA(usuarioId)) {
            throw new AcessoNegadoException("Você só pode excluir a própria ficha.");
        }
        fichas.delete(ficha);
        fichas.flush();
        eventos.publishEvent(new FichaExcluidaEvent(mesaId, fichaId, ficha.getNome()));
        // Só depois do commit: se algo falhar, ninguém vê a ficha sumir.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publicador.publicar(mesaId, EVENTO_FICHA_REMOVIDA, Map.of("fichaId", fichaId));
            }
        });
    }

    /** O mestre passa a ficha para outro participante, ou a torna NPC ({@code donoId} nulo). */
    @Transactional
    public FichaResponse trocarDono(UUID mesaId, UUID fichaId, UUID usuarioId, UUID novoDono) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        if (participacao.getPapel() != Papel.MESTRE) {
            throw new AcessoNegadoException("Só o mestre troca o dono de uma ficha.");
        }
        Ficha ficha = buscarVisivel(mesaId, fichaId, usuarioId, participacao);
        String nomeDoNovo = "NPC";
        if (novoDono != null) {
            nomeDoNovo = participacoes.buscarNaMesa(mesaId, novoDono)
                    .map(p -> p.getUsuario().getNomeExibicao())
                    .orElseThrow(() -> new RequisicaoInvalidaException("donoId",
                            "O novo dono não participa desta mesa."));
        }
        if (Objects.equals(ficha.getDonoId(), novoDono)) {
            return resposta(ficha);
        }
        String nomeDoAntigo = ficha.ehNpc() ? "NPC" : participacoes.buscarNaMesa(mesaId, ficha.getDonoId())
                .map(p -> p.getUsuario().getNomeExibicao())
                .orElse("ex-participante");
        ficha.transferir(novoDono);
        fichas.save(ficha);
        estados.aoTrocarDono(fichaId, mesaId, novoDono);
        historico.registrar(mesaId, fichaId, usuarioId, TipoAlteracaoFicha.FICHA,
                "dono", nomeDoAntigo, nomeDoNovo, "Dono alterado");
        return resposta(ficha);
    }

    private UUID resolverDono(UUID mesaId, UUID usuarioId, Participacao participacao, UUID donoPedido) {
        if (participacao.getPapel() != Papel.MESTRE) {
            if (donoPedido != null && !donoPedido.equals(usuarioId)) {
                throw new AcessoNegadoException("Jogador só pode criar a própria ficha.");
            }
            return usuarioId;
        }
        if (donoPedido != null && participacoes.buscarNaMesa(mesaId, donoPedido).isEmpty()) {
            throw new RequisicaoInvalidaException("donoId", "O dono informado não participa desta mesa.");
        }
        return donoPedido;
    }

    private Participacao exigirParticipacao(UUID mesaId, UUID usuarioId) {
        return participacoes.buscarNaMesa(mesaId, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Mesa não encontrada."));
    }

    private FichaResponse resposta(Ficha ficha) {
        String sistema = calculadora.definicaoDoSistemaDaMesa(ficha.getMesaId()).id();
        return new FichaResponse(
                ficha.getId(),
                ficha.getMesaId(),
                ficha.getDonoId(),
                ficha.getNome(),
                sistema,
                calculadora.lerValoresBase(ficha.getValoresBase()),
                calculadora.calcular(ficha.getId()).todos(),
                ficha.getAtualizadoEm(),
                ficha.getFotoVersao());
    }
}
