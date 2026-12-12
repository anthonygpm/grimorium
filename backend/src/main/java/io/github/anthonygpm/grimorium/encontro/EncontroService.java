package io.github.anthonygpm.grimorium.encontro;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.encontro.EncontroDtos.AdicionarCombatenteRequest;
import io.github.anthonygpm.grimorium.encontro.EncontroDtos.CombatenteResponse;
import io.github.anthonygpm.grimorium.encontro.EncontroDtos.EncontroEstadoResponse;
import io.github.anthonygpm.grimorium.encontro.EncontroDtos.EncontroResponse;
import io.github.anthonygpm.grimorium.encontro.EncontroDtos.IniciarEncontroRequest;
import io.github.anthonygpm.grimorium.encontro.EncontroDtos.ReordenarCombatentesRequest;
import io.github.anthonygpm.grimorium.erro.AcessoNegadoException;
import io.github.anthonygpm.grimorium.erro.ConflitoException;
import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;
import io.github.anthonygpm.grimorium.erro.RequisicaoInvalidaException;
import io.github.anthonygpm.grimorium.estado.EstadoFicha;
import io.github.anthonygpm.grimorium.estado.EstadoFichaRepository;
import io.github.anthonygpm.grimorium.ficha.CalculadoraDeFicha;
import io.github.anthonygpm.grimorium.ficha.FichaCalculada;
import io.github.anthonygpm.grimorium.ficha.FichaExcluidaEvent;
import io.github.anthonygpm.grimorium.mesa.Papel;
import io.github.anthonygpm.grimorium.mesa.Participacao;
import io.github.anthonygpm.grimorium.mesa.ParticipacaoRepository;

/**
 * Gerencia encontros ativos, ordem de iniciativa, avanço/retorno de turno e sincronização em tempo real.
 */
@Service
public class EncontroService {

    public static final String EVENTO_ATUALIZADO = "ENCONTRO_ATUALIZADO";
    private static final int MAX_COMBATENTES = 50;
    private static final String CHAVE_INICIATIVA = "iniciativa";

    private static final Comparator<Combatente> ORDEM_INICIATIVA = Comparator
            .comparingInt(Combatente::getIniciativa).reversed()
            .thenComparing(Comparator.comparingInt(Combatente::getBonusIniciativa).reversed())
            .thenComparing(Combatente::getNome, String.CASE_INSENSITIVE_ORDER);

    private final EncontroRepository encontros;
    private final CombatenteRepository combatentes;
    private final ParticipacaoRepository participacoes;
    private final EstadoFichaRepository estados;
    private final CalculadoraDeFicha calculadora;
    private final ApplicationEventPublisher publicadorEventos;
    private final SecureRandom random = new SecureRandom();

    public EncontroService(EncontroRepository encontros,
                           CombatenteRepository combatentes,
                           ParticipacaoRepository participacoes,
                           EstadoFichaRepository estados,
                           CalculadoraDeFicha calculadora,
                           ApplicationEventPublisher publicadorEventos) {
        this.encontros = encontros;
        this.combatentes = combatentes;
        this.participacoes = participacoes;
        this.estados = estados;
        this.calculadora = calculadora;
        this.publicadorEventos = publicadorEventos;
    }

    @Transactional(readOnly = true)
    public EncontroEstadoResponse consultar(UUID mesaId, UUID usuarioId) {
        exigirParticipacao(mesaId, usuarioId);
        return encontros.findByMesaIdAndAtivoTrue(mesaId)
                .map(encontro -> estadoDe(encontro, combatentes.findByEncontroIdOrderByOrdemAsc(encontro.getId())))
                .orElseGet(EncontroEstadoResponse::inativo);
    }

    @Transactional
    public EncontroEstadoResponse iniciar(UUID mesaId, UUID usuarioId, IniciarEncontroRequest pedido) {
        exigirMestre(mesaId, usuarioId);
        if (encontros.existsByMesaIdAndAtivoTrue(mesaId)) {
            throw new ConflitoException("Já existe um encontro ativo nesta mesa.");
        }

        String nome = (pedido != null && pedido.nome() != null && !pedido.nome().isBlank())
                ? pedido.nome().trim()
                : "Encontro";

        Encontro encontro;
        try {
            encontro = encontros.saveAndFlush(new Encontro(mesaId, nome));
        } catch (DataIntegrityViolationException e) {
            throw new ConflitoException("Já existe um encontro ativo nesta mesa.");
        }

        List<Combatente> lista = new ArrayList<>();
        if (pedido != null && pedido.combatentes() != null && !pedido.combatentes().isEmpty()) {
            if (pedido.combatentes().size() > MAX_COMBATENTES) {
                throw new RequisicaoInvalidaException(
                        "combatentes",
                        "Limite de combatentes atingido neste encontro.");
            }
            for (int i = 0; i < pedido.combatentes().size(); i++) {
                lista.add(criarCombatente(encontro.getId(), mesaId, pedido.combatentes().get(i), i));
            }
            if (pedido.deveOrdenarPorIniciativa()) {
                lista.sort(ORDEM_INICIATIVA);
            }
            renumerarOrdem(lista);
            lista = combatentes.saveAll(lista);
        }

        return publicarERetornar(encontro, lista);
    }

    @Transactional
    public EncontroEstadoResponse adicionarCombatente(UUID mesaId, UUID usuarioId, AdicionarCombatenteRequest pedido) {
        exigirMestre(mesaId, usuarioId);
        Encontro encontro = carregarAtivoParaEdicao(mesaId);
        List<Combatente> lista = new ArrayList<>(combatentes.findByEncontroIdOrderByOrdemAsc(encontro.getId()));
        if (lista.size() >= MAX_COMBATENTES) {
            throw new RequisicaoInvalidaException(
                    "combatentes",
                    "Limite de combatentes atingido neste encontro.");
        }

        boolean inicioDoEncontro = encontro.getRodada() == 1 && encontro.getIndiceTurno() == 0;
        UUID combatenteAtualId = inicioDoEncontro ? null : idCombatenteAtual(encontro, lista);
        Combatente novo = criarCombatente(encontro.getId(), mesaId, pedido, lista.size());
        lista.add(novo);

        if (!pedido.deveManterOrdemManual()) {
            lista.sort(ORDEM_INICIATIVA);
        }
        renumerarOrdem(lista);
        List<Combatente> salvos = combatentes.saveAll(lista);

        if (combatenteAtualId != null) {
            int novoIndice = encontrarIndice(salvos, combatenteAtualId);
            if (novoIndice >= 0) {
                encontro.definirIndiceTurno(novoIndice);
                encontros.save(encontro);
            }
        }

        return publicarERetornar(encontro, salvos);
    }

    @Transactional
    public EncontroEstadoResponse removerCombatente(UUID mesaId, UUID combatenteId, UUID usuarioId) {
        exigirMestre(mesaId, usuarioId);
        Encontro encontro = carregarAtivoParaEdicao(mesaId);
        List<Combatente> lista = new ArrayList<>(combatentes.findByEncontroIdOrderByOrdemAsc(encontro.getId()));

        int indiceRemovido = encontrarIndice(lista, combatenteId);
        if (indiceRemovido < 0) {
            throw new RecursoNaoEncontradoException("Combatente não encontrado neste encontro.");
        }

        Combatente alvo = lista.remove(indiceRemovido);
        combatentes.delete(alvo);
        combatentes.flush();

        renumerarOrdem(lista);
        List<Combatente> salvos = combatentes.saveAll(lista);
        encontro.ajustarIndiceAposRemocao(indiceRemovido, salvos.size());
        encontros.save(encontro);

        return publicarERetornar(encontro, salvos);
    }

    /**
     * Uma ficha foi excluída: o combatente dela sai do encontro ativo (sem checar papel, porque
     * quem excluiu já foi autorizado), com o turno ajustado como numa remoção normal.
     */
    @EventListener
    public void aoExcluirFicha(FichaExcluidaEvent evento) {
        encontros.buscarAtivoParaEdicao(evento.mesaId()).ifPresent(encontro -> {
            List<Combatente> lista = new ArrayList<>(combatentes.findByEncontroIdOrderByOrdemAsc(encontro.getId()));
            boolean removeu = false;
            for (int i = lista.size() - 1; i >= 0; i--) {
                if (evento.fichaId().equals(lista.get(i).getFichaId())) {
                    combatentes.delete(lista.remove(i));
                    encontro.ajustarIndiceAposRemocao(i, lista.size());
                    removeu = true;
                }
            }
            if (!removeu) {
                return;
            }
            combatentes.flush();
            renumerarOrdem(lista);
            List<Combatente> salvos = combatentes.saveAll(lista);
            encontros.save(encontro);
            publicarERetornar(encontro, salvos);
        });
    }

    @Transactional
    public EncontroEstadoResponse reordenar(UUID mesaId, UUID usuarioId, ReordenarCombatentesRequest pedido) {
        exigirMestre(mesaId, usuarioId);
        Encontro encontro = carregarAtivoParaEdicao(mesaId);
        List<Combatente> atuais = combatentes.findByEncontroIdOrderByOrdemAsc(encontro.getId());

        List<UUID> novaOrdemIds = pedido.combatenteIds();
        Set<UUID> conjuntoInformado = new HashSet<>(novaOrdemIds);
        if (novaOrdemIds.size() != atuais.size() || conjuntoInformado.size() != atuais.size()) {
            throw new RequisicaoInvalidaException(
                    "combatenteIds",
                    "A nova ordem deve conter exatamente todos os combatentes do encontro.");
        }

        Map<UUID, Combatente> porId = new HashMap<>();
        for (Combatente c : atuais) {
            porId.put(c.getId(), c);
        }

        List<Combatente> reordenados = new ArrayList<>(atuais.size());
        for (int i = 0; i < novaOrdemIds.size(); i++) {
            Combatente combatente = porId.get(novaOrdemIds.get(i));
            if (combatente == null) {
                throw new RequisicaoInvalidaException(
                        "combatenteIds",
                        "A nova ordem deve conter exatamente todos os combatentes do encontro.");
            }
            combatente.definirOrdem(i);
            reordenados.add(combatente);
        }

        List<Combatente> salvos = combatentes.saveAll(reordenados);
        if (!salvos.isEmpty() && encontro.getIndiceTurno() >= salvos.size()) {
            encontro.definirIndiceTurno(0);
            encontros.save(encontro);
        }

        return publicarERetornar(encontro, salvos);
    }

    @Transactional
    public EncontroEstadoResponse ordenarPorIniciativa(UUID mesaId, UUID usuarioId) {
        exigirMestre(mesaId, usuarioId);
        Encontro encontro = carregarAtivoParaEdicao(mesaId);
        List<Combatente> lista = new ArrayList<>(combatentes.findByEncontroIdOrderByOrdemAsc(encontro.getId()));
        if (lista.isEmpty()) {
            return estadoDe(encontro, lista);
        }

        boolean inicioDoEncontro = encontro.getRodada() == 1 && encontro.getIndiceTurno() == 0;
        UUID combatenteAtualId = inicioDoEncontro ? null : idCombatenteAtual(encontro, lista);

        lista.sort(ORDEM_INICIATIVA);
        renumerarOrdem(lista);
        List<Combatente> salvos = combatentes.saveAll(lista);

        if (inicioDoEncontro) {
            encontro.definirIndiceTurno(0);
        } else if (combatenteAtualId != null) {
            int novoIndice = encontrarIndice(salvos, combatenteAtualId);
            encontro.definirIndiceTurno(Math.max(novoIndice, 0));
        }
        encontros.save(encontro);

        return publicarERetornar(encontro, salvos);
    }

    @Transactional
    public EncontroEstadoResponse avancarTurno(UUID mesaId, UUID usuarioId) {
        exigirMestre(mesaId, usuarioId);
        Encontro encontro = carregarAtivoParaEdicao(mesaId);
        List<Combatente> lista = combatentes.findByEncontroIdOrderByOrdemAsc(encontro.getId());

        encontro.avancarTurno(lista.size());
        encontros.save(encontro);
        return publicarERetornar(encontro, lista);
    }

    @Transactional
    public EncontroEstadoResponse voltarTurno(UUID mesaId, UUID usuarioId) {
        exigirMestre(mesaId, usuarioId);
        Encontro encontro = carregarAtivoParaEdicao(mesaId);
        List<Combatente> lista = combatentes.findByEncontroIdOrderByOrdemAsc(encontro.getId());

        encontro.voltarTurno(lista.size());
        encontros.save(encontro);
        return publicarERetornar(encontro, lista);
    }

    @Transactional
    public EncontroEstadoResponse encerrar(UUID mesaId, UUID usuarioId) {
        exigirMestre(mesaId, usuarioId);
        Encontro encontro = carregarAtivoParaEdicao(mesaId);
        encontro.encerrar(Instant.now());
        encontros.save(encontro);

        EncontroEstadoResponse inativo = EncontroEstadoResponse.inativo();
        publicadorEventos.publishEvent(new EncontroAtualizadoEvent(mesaId, inativo));
        return inativo;
    }

    private Participacao exigirParticipacao(UUID mesaId, UUID usuarioId) {
        return participacoes.buscarNaMesa(mesaId, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Mesa não encontrada."));
    }

    private Participacao exigirMestre(UUID mesaId, UUID usuarioId) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        if (participacao.getPapel() != Papel.MESTRE) {
            throw new AcessoNegadoException("Apenas o mestre pode controlar o encontro.");
        }
        return participacao;
    }

    private Encontro carregarAtivoParaEdicao(UUID mesaId) {
        return encontros.buscarAtivoParaEdicao(mesaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Nenhum encontro ativo nesta mesa."));
    }

    private Combatente criarCombatente(UUID encontroId,
                                       UUID mesaId,
                                       AdicionarCombatenteRequest pedido,
                                       int ordem) {
        EstadoFicha estado = null;
        if (pedido.fichaId() != null) {
            estado = estados.findById(pedido.fichaId())
                    .filter(e -> e.getMesaId().equals(mesaId))
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Ficha não encontrada nesta mesa."));
        }
        String nome = resolverNomeCombatente(pedido, estado);
        int bonus;
        int iniciativa;

        if (pedido.deveRolarIniciativa()) {
            bonus = resolverBonusIniciativa(pedido);
            iniciativa = (random.nextInt(20) + 1) + bonus;
        } else {
            if (pedido.iniciativa() == null) {
                throw new RequisicaoInvalidaException(
                        "iniciativa",
                        "Informe o valor da iniciativa ou marque para rolar.");
            }
            bonus = pedido.bonusIniciativa() != null ? pedido.bonusIniciativa() : 0;
            iniciativa = pedido.iniciativa();
        }

        return new Combatente(
                encontroId,
                pedido.fichaId(),
                nome,
                pedido.ehNpc(),
                iniciativa,
                bonus,
                ordem);
    }

    private String resolverNomeCombatente(AdicionarCombatenteRequest pedido, EstadoFicha estado) {
        if (pedido.nome() != null && !pedido.nome().isBlank()) {
            return pedido.nome().trim();
        }
        if (estado != null) {
            return estado.getNomePersonagem();
        }
        throw new RequisicaoInvalidaException("nome", "Informe o nome do combatente.");
    }

    private int resolverBonusIniciativa(AdicionarCombatenteRequest pedido) {
        if (pedido.bonusIniciativa() != null) {
            return pedido.bonusIniciativa();
        }
        if (pedido.fichaId() != null) {
            FichaCalculada calculada = calculadora.calcular(pedido.fichaId());
            return calculada.possui(CHAVE_INICIATIVA) ? calculada.valor(CHAVE_INICIATIVA) : 0;
        }
        return 0;
    }

    private static void renumerarOrdem(List<Combatente> lista) {
        for (int i = 0; i < lista.size(); i++) {
            lista.get(i).definirOrdem(i);
        }
    }

    private static UUID idCombatenteAtual(Encontro encontro, List<Combatente> lista) {
        if (lista.isEmpty()) {
            return null;
        }
        int indice = Math.min(Math.max(encontro.getIndiceTurno(), 0), lista.size() - 1);
        return lista.get(indice).getId();
    }

    private static int encontrarIndice(List<Combatente> lista, UUID combatenteId) {
        for (int i = 0; i < lista.size(); i++) {
            if (lista.get(i).getId().equals(combatenteId)) {
                return i;
            }
        }
        return -1;
    }

    private EncontroEstadoResponse publicarERetornar(Encontro encontro, List<Combatente> lista) {
        EncontroEstadoResponse estado = estadoDe(encontro, lista);
        publicadorEventos.publishEvent(new EncontroAtualizadoEvent(encontro.getMesaId(), estado));
        return estado;
    }

    private static EncontroEstadoResponse estadoDe(Encontro encontro, List<Combatente> lista) {
        int indiceValido = lista.isEmpty()
                ? 0
                : Math.min(Math.max(encontro.getIndiceTurno(), 0), lista.size() - 1);
        UUID combatenteAtualId = lista.isEmpty() ? null : lista.get(indiceValido).getId();

        List<CombatenteResponse> itens = new ArrayList<>(lista.size());
        for (int i = 0; i < lista.size(); i++) {
            Combatente c = lista.get(i);
            itens.add(new CombatenteResponse(
                    c.getId(),
                    c.getFichaId(),
                    c.getNome(),
                    c.isNpc(),
                    c.getIniciativa(),
                    c.getBonusIniciativa(),
                    c.getOrdem(),
                    i == indiceValido));
        }

        return EncontroEstadoResponse.ativo(new EncontroResponse(
                encontro.getId(),
                encontro.getMesaId(),
                encontro.getNome(),
                encontro.getRodada(),
                indiceValido,
                combatenteAtualId,
                encontro.getCriadoEm(),
                itens));
    }
}
