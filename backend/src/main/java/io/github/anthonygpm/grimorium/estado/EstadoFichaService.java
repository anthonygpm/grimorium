package io.github.anthonygpm.grimorium.estado;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.erro.AcessoNegadoException;
import io.github.anthonygpm.grimorium.erro.ConflitoException;
import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;
import io.github.anthonygpm.grimorium.estado.EstadoFichaDtos.EstadoFichaResponse;
import io.github.anthonygpm.grimorium.estado.EstadoFichaDtos.RecursoEstadoResponse;
import io.github.anthonygpm.grimorium.ficha.CalculadoraDeFicha;
import io.github.anthonygpm.grimorium.ficha.FichaCalculada;
import io.github.anthonygpm.grimorium.historico.HistoricoFichaService;
import io.github.anthonygpm.grimorium.historico.TipoAlteracaoFicha;
import io.github.anthonygpm.grimorium.mesa.Papel;
import io.github.anthonygpm.grimorium.mesa.Participacao;
import io.github.anthonygpm.grimorium.mesa.ParticipacaoRepository;
import io.github.anthonygpm.grimorium.realtime.PublicadorDaMesa;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gerencia PV atual, PV temporário e recursos gastos das fichas durante uma sessão,
 * obtendo máximos de {@link CalculadoraDeFicha} e publicando atualizações em tempo real.
 */
@Service
public class EstadoFichaService {

    public static final String EVENTO_ATUALIZADO = "ESTADO_FICHA_ATUALIZADO";
    private static final String PREFIXO_RECURSO_MAX = "recurso_max_";
    private static final TypeReference<Map<String, Integer>> MAPA_RECURSOS = new TypeReference<>() {};

    private final EstadoFichaRepository estados;
    private final ParticipacaoRepository participacoes;
    private final CalculadoraDeFicha calculadora;
    private final PublicadorDaMesa publicador;
    private final JsonMapper jsonMapper;
    private final HistoricoFichaService historico;

    public EstadoFichaService(EstadoFichaRepository estados,
                              ParticipacaoRepository participacoes,
                              CalculadoraDeFicha calculadora,
                              PublicadorDaMesa publicador,
                              JsonMapper jsonMapper,
                              HistoricoFichaService historico) {
        this.estados = estados;
        this.participacoes = participacoes;
        this.calculadora = calculadora;
        this.publicador = publicador;
        this.jsonMapper = jsonMapper;
        this.historico = historico;
    }

    @Transactional(readOnly = true)
    public List<EstadoFichaResponse> listar(UUID mesaId, UUID usuarioId) {
        exigirParticipacao(mesaId, usuarioId);
        return estados.findByMesaIdOrderByNomePersonagemAsc(mesaId).stream()
                .map(estado -> respostaDe(estado, calculadora.calcular(estado.getFichaId())))
                .toList();
    }

    /**
     * Cria o estado ao vivo de uma ficha recém-criada, com PV cheio. Chamado pela
     * {@code FichaService}: o estado sempre nasce junto com a ficha.
     */
    @Transactional
    public EstadoFichaResponse criarParaFicha(UUID fichaId, UUID mesaId, UUID donoId, String nomePersonagem) {
        if (estados.existsById(fichaId)) {
            throw new ConflitoException("Já existe estado ao vivo para esta ficha.");
        }
        FichaCalculada calculada = calculadora.calcular(fichaId);
        EstadoFicha salvo = estados.save(new EstadoFicha(fichaId, mesaId, donoId, nomePersonagem, pvMaximo(calculada)));

        EstadoFichaResponse resposta = respostaDe(salvo, calculada);
        publicador.publicar(mesaId, EVENTO_ATUALIZADO, resposta);
        return resposta;
    }

    /**
     * A ficha mudou (nome ou valores base): atualiza o nome e republica o estado com os
     * novos máximos. O PV atual não muda; se o máximo caiu, a resposta já limita ao máximo.
     */
    @Transactional
    public void aoAlterarFicha(UUID fichaId, UUID mesaId, String nomePersonagem) {
        estados.findByFichaIdAndMesaId(fichaId, mesaId).ifPresent(estado -> {
            estado.renomear(nomePersonagem);
            salvarEPublicar(mesaId, estado, calculadora.calcular(fichaId));
        });
    }

    /** A foto da ficha mudou: o card ao vivo troca as letras pela foto (ou volta às letras). */
    @Transactional
    public void aoTrocarFoto(UUID fichaId, UUID mesaId, Long fotoVersao) {
        estados.findByFichaIdAndMesaId(fichaId, mesaId).ifPresent(estado -> {
            estado.definirFotoVersao(fotoVersao);
            salvarEPublicar(mesaId, estado, calculadora.calcular(fichaId));
        });
    }

    /** A ficha mudou de dono: o estado acompanha e a mesa ao vivo recebe quem pode editar. */
    @Transactional
    public void aoTrocarDono(UUID fichaId, UUID mesaId, UUID donoId) {
        estados.findByFichaIdAndMesaId(fichaId, mesaId).ifPresent(estado -> {
            estado.transferir(donoId);
            salvarEPublicar(mesaId, estado, calculadora.calcular(fichaId));
        });
    }

    @Transactional(readOnly = true)
    public EstadoFichaResponse buscar(UUID mesaId, UUID fichaId, UUID usuarioId) {
        exigirParticipacao(mesaId, usuarioId);
        EstadoFicha estado = estados.findById(fichaId)
                .filter(e -> e.getMesaId().equals(mesaId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estado da ficha não encontrado."));
        return respostaDe(estado, calculadora.calcular(fichaId));
    }

    @Transactional
    public EstadoFichaResponse aplicarDano(UUID mesaId, UUID fichaId, UUID usuarioId, int dano) {
        EstadoFicha estado = carregarParaEdicao(mesaId, fichaId, usuarioId);
        int pvAntes = estado.getPvAtual();
        int pvTempAntes = estado.getPvTemporario();

        estado.aplicarDano(dano);
        EstadoFichaResponse resposta = salvarEPublicar(mesaId, estado, calculadora.calcular(fichaId));

        if (pvTempAntes != estado.getPvTemporario()) {
            historico.registrar(mesaId, fichaId, usuarioId, TipoAlteracaoFicha.PV_TEMPORARIO,
                    "pv_temporario", String.valueOf(pvTempAntes), String.valueOf(estado.getPvTemporario()),
                    "Absorveu dano de " + dano);
        }
        if (pvAntes != estado.getPvAtual() || pvTempAntes == estado.getPvTemporario()) {
            historico.registrar(mesaId, fichaId, usuarioId, TipoAlteracaoFicha.PV,
                    "pv_atual", String.valueOf(pvAntes), String.valueOf(estado.getPvAtual()),
                    "Dano de " + dano);
        }
        return resposta;
    }

    @Transactional
    public EstadoFichaResponse aplicarCura(UUID mesaId, UUID fichaId, UUID usuarioId, int cura) {
        EstadoFicha estado = carregarParaEdicao(mesaId, fichaId, usuarioId);
        FichaCalculada calculada = calculadora.calcular(fichaId);
        int pvAntes = estado.getPvAtual();

        estado.aplicarCura(cura, pvMaximo(calculada));
        EstadoFichaResponse resposta = salvarEPublicar(mesaId, estado, calculada);

        historico.registrar(mesaId, fichaId, usuarioId, TipoAlteracaoFicha.PV,
                "pv_atual", String.valueOf(pvAntes), String.valueOf(estado.getPvAtual()),
                "Cura de " + cura);
        return resposta;
    }

    @Transactional
    public EstadoFichaResponse definirPvTemporario(UUID mesaId, UUID fichaId, UUID usuarioId, int valor) {
        EstadoFicha estado = carregarParaEdicao(mesaId, fichaId, usuarioId);
        int pvTempAntes = estado.getPvTemporario();

        estado.definirPvTemporario(valor);
        EstadoFichaResponse resposta = salvarEPublicar(mesaId, estado, calculadora.calcular(fichaId));

        historico.registrar(mesaId, fichaId, usuarioId, TipoAlteracaoFicha.PV_TEMPORARIO,
                "pv_temporario", String.valueOf(pvTempAntes), String.valueOf(estado.getPvTemporario()),
                "PV temporário definido");
        return resposta;
    }

    @Transactional
    public EstadoFichaResponse alterarRecurso(UUID mesaId, UUID fichaId, UUID usuarioId, String chave, int gasto) {
        EstadoFicha estado = carregarParaEdicao(mesaId, fichaId, usuarioId);
        FichaCalculada calculada = calculadora.calcular(fichaId);
        Map<String, Integer> maximos = maximosDeRecursos(calculada);

        Integer maximo = maximos.get(chave);
        if (maximo == null) {
            throw new EstadoInvalidoException("Recurso desconhecido para esta ficha: " + chave);
        }
        if (gasto > maximo) {
            throw new EstadoInvalidoException("Gasto de \"" + chave + "\" não pode passar do máximo (" + maximo + ").");
        }

        Map<String, Integer> gastos = new TreeMap<>(lerRecursosGastos(estado.getRecursosGastos()));
        int gastoAntes = Math.min(maximo, Math.max(0, gastos.getOrDefault(chave, 0)));
        if (gasto == 0) {
            gastos.remove(chave);
        } else {
            gastos.put(chave, gasto);
        }
        estado.atualizarRecursosGastos(jsonMapper.writeValueAsString(gastos));
        EstadoFichaResponse resposta = salvarEPublicar(mesaId, estado, calculada);

        int dispAntes = Math.max(0, maximo - gastoAntes);
        int dispDepois = Math.max(0, maximo - gasto);
        historico.registrar(mesaId, fichaId, usuarioId, TipoAlteracaoFicha.RECURSO,
                chave, dispAntes + "/" + maximo, dispDepois + "/" + maximo,
                "Gasto: " + gastoAntes + " -> " + gasto);
        return resposta;
    }

    private EstadoFichaResponse salvarEPublicar(UUID mesaId, EstadoFicha estado, FichaCalculada calculada) {
        EstadoFicha salvo = estados.save(estado);
        EstadoFichaResponse resposta = respostaDe(salvo, calculada);
        publicador.publicar(mesaId, EVENTO_ATUALIZADO, resposta);
        return resposta;
    }

    private Participacao exigirParticipacao(UUID mesaId, UUID usuarioId) {
        return participacoes.buscarNaMesa(mesaId, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Mesa não encontrada."));
    }

    private EstadoFicha carregarParaEdicao(UUID mesaId, UUID fichaId, UUID usuarioId) {
        Participacao participacao = exigirParticipacao(mesaId, usuarioId);
        EstadoFicha estado = estados.findByFichaIdAndMesaId(fichaId, mesaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estado da ficha não encontrado."));

        if (participacao.getPapel() != Papel.MESTRE && !estado.pertenceA(usuarioId)) {
            throw new AcessoNegadoException("Você só pode alterar a própria ficha.");
        }
        return estado;
    }

    private EstadoFichaResponse respostaDe(EstadoFicha estado, FichaCalculada calculada) {
        Map<String, Integer> maximos = maximosDeRecursos(calculada);
        Map<String, Integer> gastos = lerRecursosGastos(estado.getRecursosGastos());

        List<RecursoEstadoResponse> recursos = maximos.entrySet().stream()
                .map(entry -> {
                    String chave = entry.getKey();
                    int maximo = entry.getValue();
                    int gasto = Math.min(maximo, Math.max(0, gastos.getOrDefault(chave, 0)));
                    int disponivel = Math.max(0, maximo - gasto);
                    return new RecursoEstadoResponse(chave, gasto, disponivel, maximo);
                })
                .toList();

        int pvMax = pvMaximo(calculada);
        return new EstadoFichaResponse(
                estado.getFichaId(),
                estado.getMesaId(),
                estado.getDonoId(),
                estado.getNomePersonagem(),
                Math.min(estado.getPvAtual(), pvMax),
                pvMax,
                estado.getPvTemporario(),
                recursos,
                estado.getAtualizadoEm(),
                estado.getFotoVersao());
    }

    private Map<String, Integer> lerRecursosGastos(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        return jsonMapper.readValue(json, MAPA_RECURSOS);
    }

    private static int pvMaximo(FichaCalculada calculada) {
        return calculada.possui("recurso_max_pv")
                ? calculada.valor("recurso_max_pv")
                : calculada.valor("pv_max");
    }

    private static Map<String, Integer> maximosDeRecursos(FichaCalculada calculada) {
        Map<String, Integer> maximos = new TreeMap<>();
        calculada.todos().forEach((chave, valor) -> {
            if (chave.startsWith(PREFIXO_RECURSO_MAX) && !chave.equals("recurso_max_pv")) {
                maximos.put(chave.substring(PREFIXO_RECURSO_MAX.length()), Math.max(0, valor));
            }
        });
        if (!maximos.containsKey("dados_de_vida") && calculada.possui("dados_de_vida_max")) {
            maximos.put("dados_de_vida", Math.max(0, calculada.valor("dados_de_vida_max")));
        }
        return maximos;
    }
}
