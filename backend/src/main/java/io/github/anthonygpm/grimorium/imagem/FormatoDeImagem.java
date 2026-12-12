package io.github.anthonygpm.grimorium.imagem;

import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reconhece PNG, JPEG e WebP pelos primeiros bytes (o tipo declarado pelo cliente não é
 * confiável) e lê fotos em data URL, como vêm nos personagens prontos de um sistema.
 */
public final class FormatoDeImagem {

    /** Uma foto recortada em 256x256 tem uns 20–40 KB; 512 KB sobra. */
    public static final int TAMANHO_MAXIMO = 512 * 1024;

    private static final Pattern DATA_URL = Pattern.compile("data:image/(png|jpeg|webp);base64,([A-Za-z0-9+/=]+)");

    private FormatoDeImagem() {
    }

    /** "image/png", "image/jpeg" ou "image/webp"; vazio se não for nenhum desses. */
    public static Optional<String> tipoDe(byte[] dados) {
        if (dados == null || dados.length < 12) {
            return Optional.empty();
        }
        if ((dados[0] & 0xFF) == 0x89 && dados[1] == 'P' && dados[2] == 'N' && dados[3] == 'G') {
            return Optional.of("image/png");
        }
        if ((dados[0] & 0xFF) == 0xFF && (dados[1] & 0xFF) == 0xD8 && (dados[2] & 0xFF) == 0xFF) {
            return Optional.of("image/jpeg");
        }
        if (dados[0] == 'R' && dados[1] == 'I' && dados[2] == 'F' && dados[3] == 'F'
                && dados[8] == 'W' && dados[9] == 'E' && dados[10] == 'B' && dados[11] == 'P') {
            return Optional.of("image/webp");
        }
        return Optional.empty();
    }

    /** Bytes de uma data URL de imagem válida e dentro do tamanho máximo; vazio se não for. */
    public static Optional<byte[]> deDataUrl(String dataUrl) {
        if (dataUrl == null) {
            return Optional.empty();
        }
        Matcher matcher = DATA_URL.matcher(dataUrl);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            byte[] dados = Base64.getDecoder().decode(matcher.group(2));
            return dados.length <= TAMANHO_MAXIMO && tipoDe(dados).isPresent() ? Optional.of(dados) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
