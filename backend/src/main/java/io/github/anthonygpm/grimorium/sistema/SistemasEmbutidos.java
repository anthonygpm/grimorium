package io.github.anthonygpm.grimorium.sistema;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

/**
 * Na inicialização, carrega no banco os sistemas que vêm com a aplicação
 * ({@code src/main/resources/sistemas-embutidos/*.json}). Uma definição inválida derruba a
 * inicialização de propósito: é um erro de quem desenvolve, não de quem joga.
 *
 * <p>Só entram aqui sistemas de licença aberta (ex.: D&D 5e pelo SRD). Ordem Paranormal
 * é importado pela tela de importação, direto na instância do grupo.
 */
@Component
public class SistemasEmbutidos implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SistemasEmbutidos.class);
    // classpath*: procura em todos os diretórios e JARs; a pasta tem nome próprio para não
    // se misturar com src/test/resources/sistemas (exemplos usados nos testes).
    static final String LOCAL = "classpath*:sistemas-embutidos/*.json";

    private final SistemaService sistemaService;

    public SistemasEmbutidos(SistemaService sistemaService) {
        this.sistemaService = sistemaService;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        for (Resource arquivo : new PathMatchingResourcePatternResolver().getResources(LOCAL)) {
            String json;
            try (InputStream entrada = arquivo.getInputStream()) {
                json = new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
            }
            try {
                var resultado = sistemaService.sincronizarEmbutido(json);
                log.info("Sistema embutido {}: {}", arquivo.getFilename(), resultado);
            } catch (DefinicaoInvalidaException e) {
                throw new IllegalStateException("Sistema embutido inválido (" + arquivo.getFilename() + "): " + e.erros(), e);
            }
        }
    }
}
