package io.github.anthonygpm.grimorium.importacao;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.erro.AcessoNegadoException;
import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;
import io.github.anthonygpm.grimorium.estado.EstadoFichaService;
import io.github.anthonygpm.grimorium.ficha.Ficha;
import io.github.anthonygpm.grimorium.ficha.FichaRepository;
import io.github.anthonygpm.grimorium.historico.HistoricoFichaService;
import io.github.anthonygpm.grimorium.historico.TipoAlteracaoFicha;
import io.github.anthonygpm.grimorium.importacao.ImpactoNaFicha.CampoAfetado;
import io.github.anthonygpm.grimorium.mesa.Mesa;
import io.github.anthonygpm.grimorium.mesa.MesaRepository;
import io.github.anthonygpm.grimorium.sistema.DefinicaoInvalidaException;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Campo;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.TipoCampo;
import io.github.anthonygpm.grimorium.sistema.ErroDeDefinicao;
import io.github.anthonygpm.grimorium.sistema.LeitorDeDefinicao;
import io.github.anthonygpm.grimorium.sistema.Sistema;
import io.github.anthonygpm.grimorium.sistema.SistemaRepository;
import io.github.anthonygpm.grimorium.sistema.SistemaResumo;
import io.github.anthonygpm.grimorium.sistema.SistemaService;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Importação de sistemas pelo site (issue #8): qualquer usuário importa, todos veem,
 * só quem importou atualiza e arquiva. Sistemas embutidos (D&D 5e) não mudam por aqui.
 *
 * <p>Atualizar vale na hora para as mesas que já usam o sistema. Se a nova versão remove
 * um campo ou troca o tipo dele, as fichas que têm valor nesse campo são listadas e nada é
 * salvo até a confirmação; ao confirmar, esses valores saem da ficha (o campo volta ao padrão)
 * e a mudança entra no histórico da ficha.
 */
@Service
public class ImportacaoDeSistemasService {

    private static final TypeReference<Map<String, Object>> MAPA = new TypeReference<>() {};

    private final SistemaRepository sistemas;
    private final SistemaService sistemaService;
    private final LeitorDeDefinicao leitor;
    private final MesaRepository mesas;
    private final FichaRepository fichas;
    private final EstadoFichaService estados;
    private final HistoricoFichaService historico;
    private final JsonMapper jsonMapper;

    public ImportacaoDeSistemasService(SistemaRepository sistemas, SistemaService sistemaService,
                                       LeitorDeDefinicao leitor, MesaRepository mesas, FichaRepository fichas,
                                       EstadoFichaService estados, HistoricoFichaService historico,
                                       JsonMapper jsonMapper) {
        this.sistemas = sistemas;
        this.sistemaService = sistemaService;
        this.leitor = leitor;
        this.mesas = mesas;
        this.fichas = fichas;
        this.estados = estados;
        this.historico = historico;
        this.jsonMapper = jsonMapper;
    }

    /** Resultado de uma atualização confirmada (ou sem impacto). */
    public record ResultadoAtualizacao(SistemaResumo sistema, int fichasAjustadas) {
    }

    @Transactional
    public SistemaResumo importar(String json, UUID usuarioId) {
        return sistemaService.resumir(sistemaService.criar(json, usuarioId), usuarioId);
    }

    @Transactional
    public ResultadoAtualizacao atualizar(String slug, String json, UUID usuarioId, boolean confirmar) {
        Sistema sistema = carregarParaAlterar(slug, usuarioId, "atualizar");
        DefinicaoSistema nova = leitor.ler(json);
        if (!slug.equals(nova.id())) {
            throw new DefinicaoInvalidaException(List.of(new ErroDeDefinicao("id",
                    "O id não pode mudar numa atualização (o deste sistema é \"" + slug
                            + "\"). Para usar outro id, importe como sistema novo.")));
        }

        Map<UUID, Mesa> mesasDoSistema = mesas.findBySistemaSlug(slug).stream()
                .collect(Collectors.toMap(Mesa::getId, Function.identity()));
        List<Ficha> fichasDoSistema = mesasDoSistema.isEmpty() ? List.of() : fichas.findByMesaIdIn(mesasDoSistema.keySet());

        Map<String, Campo> camposNovos = nova.campos().stream()
                .collect(Collectors.toMap(Campo::chave, Function.identity()));
        List<ImpactoNaFicha> impactos = new ArrayList<>();
        Map<UUID, Map<String, Object>> valoresPorFicha = new LinkedHashMap<>();
        for (Ficha ficha : fichasDoSistema) {
            Map<String, Object> valores = lerValores(ficha);
            valoresPorFicha.put(ficha.getId(), valores);
            List<CampoAfetado> afetados = camposAfetados(valores, camposNovos);
            if (!afetados.isEmpty()) {
                impactos.add(new ImpactoNaFicha(ficha.getId(), ficha.getNome(), ficha.getMesaId(),
                        mesasDoSistema.get(ficha.getMesaId()).getNome(), afetados));
            }
        }
        if (!impactos.isEmpty() && !confirmar) {
            throw new AtualizacaoPrecisaDeConfirmacaoException(impactos);
        }

        sistema.atualizar(nova, jsonMapper.writeValueAsString(nova));
        sistemas.saveAndFlush(sistema);

        Map<UUID, ImpactoNaFicha> impactoPorFicha = impactos.stream()
                .collect(Collectors.toMap(ImpactoNaFicha::fichaId, Function.identity()));
        for (Ficha ficha : fichasDoSistema) {
            ImpactoNaFicha impacto = impactoPorFicha.get(ficha.getId());
            if (impacto != null) {
                ajustarFicha(ficha, valoresPorFicha.get(ficha.getId()), impacto, nova, usuarioId);
            }
            // Fórmulas e máximos podem ter mudado: o estado ao vivo republica para quem está na mesa.
            estados.aoAlterarFicha(ficha.getId(), ficha.getMesaId(), ficha.getNome());
        }
        return new ResultadoAtualizacao(sistemaService.resumir(sistema, usuarioId), impactos.size());
    }

    @Transactional
    public SistemaResumo definirArquivado(String slug, boolean arquivado, UUID usuarioId) {
        Sistema sistema = carregarParaAlterar(slug, usuarioId, arquivado ? "arquivar" : "desarquivar");
        sistema.definirArquivado(arquivado);
        return sistemaService.resumir(sistema, usuarioId);
    }

    private Sistema carregarParaAlterar(String slug, UUID usuarioId, String acao) {
        Sistema sistema = sistemas.buscarParaAlterar(slug)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Sistema não encontrado."));
        if (sistema.ehEmbutido()) {
            throw new AcessoNegadoException("Sistemas que vêm com o Grimorium não podem ser alterados pelo site.");
        }
        if (!sistema.importadoPor(usuarioId)) {
            throw new AcessoNegadoException("Só quem importou o sistema pode " + acao + ".");
        }
        return sistema;
    }

    private Map<String, Object> lerValores(Ficha ficha) {
        String json = ficha.getValoresBase();
        return json == null || json.isBlank() ? new LinkedHashMap<>() : new LinkedHashMap<>(jsonMapper.readValue(json, MAPA));
    }

    /** Valores que não servem na nova definição, na mesma regra do {@code AvaliadorDeFicha}. */
    private static List<CampoAfetado> camposAfetados(Map<String, Object> valores, Map<String, Campo> camposNovos) {
        List<CampoAfetado> afetados = new ArrayList<>();
        valores.forEach((chave, valor) -> {
            Campo campo = camposNovos.get(chave);
            if (campo == null) {
                afetados.add(new CampoAfetado(chave, texto(valor), "O campo foi removido do sistema."));
            } else if (valor != null && !tipoCompativel(campo.tipo(), valor)) {
                afetados.add(new CampoAfetado(chave, texto(valor), campo.tipo() == TipoCampo.BOOLEANO
                        ? "O campo agora é sim/não; volta ao padrão."
                        : "O campo agora é um número inteiro; volta ao padrão."));
            }
        });
        return afetados;
    }

    private static boolean tipoCompativel(TipoCampo tipo, Object valor) {
        return tipo == TipoCampo.BOOLEANO ? valor instanceof Boolean : valor instanceof Integer;
    }

    private void ajustarFicha(Ficha ficha, Map<String, Object> valores, ImpactoNaFicha impacto,
                              DefinicaoSistema nova, UUID usuarioId) {
        for (CampoAfetado campo : impacto.campos()) {
            valores.remove(campo.chave());
        }
        ficha.atualizar(ficha.getNome(), jsonMapper.writeValueAsString(valores));
        fichas.save(ficha);
        String detalhe = "Sistema \"" + nova.nome() + "\" atualizado para a versão " + nova.versao();
        for (CampoAfetado campo : impacto.campos()) {
            historico.registrar(ficha.getMesaId(), ficha.getId(), usuarioId, TipoAlteracaoFicha.VALOR_BASE,
                    campo.chave(), campo.valorAtual(), null, detalhe + ": " + campo.motivo());
        }
    }

    private static String texto(Object valor) {
        return valor == null ? null : String.valueOf(valor);
    }
}
