package io.github.anthonygpm.grimorium.ficha;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

/**
 * IMPLEMENTAÇÃO PROVISÓRIA. Devolve sempre o mesmo guerreiro de D&D 5e nível 5,
 * para a trilha B desenvolver rolagens e estado ao vivo antes do motor real existir.
 * Será trocada pela calculadora real na issue #11 (ficha), que junta a ficha salva,
 * a definição do sistema e o {@link AvaliadorDeFicha}.
 *
 * <p>Personagem: FOR 16, DES 14, CON 15, INT 10, SAB 12, CAR 8; proficiente em
 * Atletismo e Percepção e nas salvaguardas de Força e Constituição.
 */
@Component
public class CalculadoraDeFichaFalsa implements CalculadoraDeFicha {

    private static final int NIVEL = 5;
    private static final int BONUS_PROFICIENCIA = 3;

    private static final Map<String, Integer> ATRIBUTOS = Map.of(
            "forca", 16, "destreza", 14, "constituicao", 15,
            "inteligencia", 10, "sabedoria", 12, "carisma", 8);

    /** Perícia → atributo de que ela depende. */
    static final Map<String, String> PERICIAS = Map.ofEntries(
            Map.entry("acrobacia", "destreza"),
            Map.entry("arcanismo", "inteligencia"),
            Map.entry("atletismo", "forca"),
            Map.entry("atuacao", "carisma"),
            Map.entry("enganacao", "carisma"),
            Map.entry("furtividade", "destreza"),
            Map.entry("historia", "inteligencia"),
            Map.entry("intimidacao", "carisma"),
            Map.entry("intuicao", "sabedoria"),
            Map.entry("investigacao", "inteligencia"),
            Map.entry("lidar_com_animais", "sabedoria"),
            Map.entry("medicina", "sabedoria"),
            Map.entry("natureza", "inteligencia"),
            Map.entry("percepcao", "sabedoria"),
            Map.entry("persuasao", "carisma"),
            Map.entry("prestidigitacao", "destreza"),
            Map.entry("religiao", "inteligencia"),
            Map.entry("sobrevivencia", "sabedoria"));

    private static final Set<String> PERICIAS_PROFICIENTES = Set.of("atletismo", "percepcao");
    private static final Set<String> SALVAGUARDAS_PROFICIENTES = Set.of("forca", "constituicao");

    @Override
    public FichaCalculada calcular(UUID fichaId) {
        Map<String, Integer> valores = new HashMap<>();
        valores.put("nivel", NIVEL);
        valores.put("bonus_proficiencia", BONUS_PROFICIENCIA);

        ATRIBUTOS.forEach((atributo, valor) -> {
            valores.put(atributo, valor);
            valores.put("mod_" + atributo, modificador(valor));
            int proficiencia = SALVAGUARDAS_PROFICIENTES.contains(atributo) ? BONUS_PROFICIENCIA : 0;
            valores.put("salvaguarda_" + atributo, modificador(valor) + proficiencia);
        });

        PERICIAS.forEach((pericia, atributo) -> {
            int proficiencia = PERICIAS_PROFICIENTES.contains(pericia) ? BONUS_PROFICIENCIA : 0;
            valores.put(pericia, modificador(ATRIBUTOS.get(atributo)) + proficiencia);
        });

        int modDestreza = modificador(ATRIBUTOS.get("destreza"));
        int modConstituicao = modificador(ATRIBUTOS.get("constituicao"));
        valores.put("iniciativa", modDestreza);
        valores.put("ca", 18); // cota de malha + escudo
        valores.put("deslocamento", 9); // metros
        valores.put("percepcao_passiva", 10 + valores.get("percepcao"));
        // Guerreiro: d10; nível 1 = 10 + CON, demais níveis = média 6 + CON.
        valores.put("pv_max", 10 + modConstituicao + (NIVEL - 1) * (6 + modConstituicao));
        valores.put("dados_de_vida_max", NIVEL);

        return new ValoresCalculados(fichaId, valores);
    }

    static int modificador(int atributo) {
        return Math.floorDiv(atributo - 10, 2);
    }
}
