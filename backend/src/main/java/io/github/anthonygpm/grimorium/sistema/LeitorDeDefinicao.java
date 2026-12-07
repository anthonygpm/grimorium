package io.github.anthonygpm.grimorium.sistema;

import java.util.List;

import org.springframework.stereotype.Component;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

/**
 * Converte o JSON enviado pelo mestre em {@link DefinicaoSistema} e valida.
 * Propriedades desconhecidas são recusadas, para pegar erros de digitação
 * (ex.: "formual" em vez de "formula") em vez de ignorá-los em silêncio.
 */
@Component
public class LeitorDeDefinicao {

    private final ObjectReader leitor;
    private final ValidadorDeSistema validador;

    public LeitorDeDefinicao(JsonMapper jsonMapper, ValidadorDeSistema validador) {
        this.leitor = jsonMapper.readerFor(DefinicaoSistema.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.validador = validador;
    }

    /**
     * @throws DefinicaoInvalidaException com todos os problemas, se o JSON for malformado ou inválido
     */
    public DefinicaoSistema ler(String json) {
        DefinicaoSistema definicao;
        try {
            definicao = leitor.readValue(json);
        } catch (JacksonException e) {
            throw new DefinicaoInvalidaException(List.of(new ErroDeDefinicao(caminhoDe(e), mensagemDe(e))));
        }
        if (definicao == null) {
            throw new DefinicaoInvalidaException(List.of(new ErroDeDefinicao("", "O JSON está vazio.")));
        }
        List<ErroDeDefinicao> erros = validador.validar(definicao);
        if (!erros.isEmpty()) {
            throw new DefinicaoInvalidaException(erros);
        }
        return definicao;
    }

    private static String caminhoDe(JacksonException e) {
        var caminho = new StringBuilder();
        for (var referencia : e.getPath()) {
            if (referencia.getPropertyName() != null) {
                if (!caminho.isEmpty()) {
                    caminho.append('.');
                }
                caminho.append(referencia.getPropertyName());
            } else if (referencia.getIndex() >= 0) {
                caminho.append('[').append(referencia.getIndex()).append(']');
            }
        }
        return caminho.toString();
    }

    private static String mensagemDe(JacksonException e) {
        String original = e.getOriginalMessage();
        if (original != null && original.contains("Unrecognized property")) {
            return "Propriedade desconhecida (verifique a grafia).";
        }
        return "JSON inválido: " + original;
    }
}
