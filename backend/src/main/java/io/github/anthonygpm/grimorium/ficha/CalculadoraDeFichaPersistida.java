package io.github.anthonygpm.grimorium.ficha;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import io.github.anthonygpm.grimorium.erro.RecursoNaoEncontradoException;
import io.github.anthonygpm.grimorium.mesa.MesaRepository;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema;
import io.github.anthonygpm.grimorium.sistema.SistemaService;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Calculadora real: junta a ficha salva, a definição do sistema da mesa e o
 * {@link AvaliadorDeFicha}. Substitui a calculadora falsa usada até a #11,
 * sem mudança para quem consome {@link CalculadoraDeFicha}.
 */
@Component
public class CalculadoraDeFichaPersistida implements CalculadoraDeFicha {

    private static final TypeReference<Map<String, Object>> MAPA = new TypeReference<>() {};

    private final FichaRepository fichas;
    private final MesaRepository mesas;
    private final SistemaService sistemas;
    private final AvaliadorDeFicha avaliador;
    private final JsonMapper jsonMapper;

    public CalculadoraDeFichaPersistida(FichaRepository fichas, MesaRepository mesas, SistemaService sistemas,
                                        AvaliadorDeFicha avaliador, JsonMapper jsonMapper) {
        this.fichas = fichas;
        this.mesas = mesas;
        this.sistemas = sistemas;
        this.avaliador = avaliador;
        this.jsonMapper = jsonMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public FichaCalculada calcular(UUID fichaId) {
        Ficha ficha = fichas.findById(fichaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Ficha não encontrada."));
        return avaliador.avaliar(fichaId, definicaoDoSistemaDaMesa(ficha.getMesaId()), lerValoresBase(ficha.getValoresBase()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DefinicaoSistema> definicaoDaMesa(UUID mesaId) {
        return Optional.of(definicaoDoSistemaDaMesa(mesaId));
    }

    /** Definição do sistema usado pela mesa. */
    DefinicaoSistema definicaoDoSistemaDaMesa(UUID mesaId) {
        String slug = mesas.findById(mesaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Mesa não encontrada."))
                .getSistemaSlug();
        return sistemas.definicaoDe(slug)
                .orElseThrow(() -> new IllegalStateException("A mesa usa o sistema \"" + slug + "\", que não existe."));
    }

    Map<String, Object> lerValoresBase(String json) {
        return json == null || json.isBlank() ? Map.of() : jsonMapper.readValue(json, MAPA);
    }
}
