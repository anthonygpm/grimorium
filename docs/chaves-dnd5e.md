# Chaves calculadas do D&D 5e

Valores que `FichaCalculada` devolve para uma ficha de D&D 5e. É o contrato entre a trilha A (regras) e a trilha B (rolagens e estado ao vivo).

- Chaves em `snake_case`, sem acento. Todo valor é inteiro.
- Chave inexistente lança `ChaveDesconhecidaException`, nunca devolve 0.
- A lista é verificada por `ContratoCalculadoraDnd5eTest`: mudar uma chave aqui exige mudar o teste, e o CI avisa a outra trilha.

## Como usar (trilha B)

```java
@Service
class ServicoDeRolagem {
    private final CalculadoraDeFicha calculadora;

    int bonusDe(UUID fichaId, String chave) {
        return calculadora.calcular(fichaId).valor(chave); // ex.: "atletismo"
    }
}
```

A implementação é `CalculadoraDeFichaPersistida`: lê a ficha salva (`/api/mesas/{mesaId}/fichas`), a definição do sistema da mesa e aplica o `AvaliadorDeFicha`. Para testar com números conhecidos, crie a ficha com os valores base do guerreiro nível 5 de `Dnd5eTest.GUERREIRO_NIVEL_5`.

## Definição do sistema

A definição real está em [`backend/src/main/resources/sistemas-embutidos/dnd5e.json`](../backend/src/main/resources/sistemas-embutidos/dnd5e.json) e é carregada no banco automaticamente quando o servidor sobe. O teste `Dnd5eTest` garante que ela cumpre este contrato e dá os mesmos números da calculadora falsa.

### Valores base (o que o jogador preenche)

| Chave | O que é | Padrão |
| --- | --- | --- |
| `nivel` | Nível total | 1 |
| `forca` … `carisma` | Atributos | 10 |
| `dado_de_vida` | Faces do dado de vida (6, 8, 10 ou 12) | 8 |
| `pv_bonus` | PV extras (talentos como Robusto, PV rolados acima da média) | 0 |
| `ca_armadura` | CA base da armadura (10 sem armadura) | 10 |
| `limite_destreza_ca` | Máximo de Destreza somado à CA (10 = sem limite, 2 = média, 0 = pesada) | 10 |
| `bonus_escudo`, `bonus_ca_outros` | Bônus de CA | 0 |
| `bonus_iniciativa` | Bônus extra de iniciativa (ex.: talento Alerta) | 0 |
| `deslocamento` | Deslocamento em metros | 9 |
| `prof_salvaguarda_<atributo>` | Proficiência na salvaguarda | `false` |
| `prof_<pericia>` | Proficiência na perícia | `false` |
| `especialista_<pericia>` | Especialização (dobra a proficiência) | `false` |

### Regras aplicadas

| Valor | Fórmula |
| --- | --- |
| Modificador | ⌊(atributo − 10) / 2⌋ |
| Bônus de proficiência | 2 + ⌊(nível − 1) / 4⌋ |
| Perícia | modificador + proficiência (× 2 se especialista) |
| CA | armadura + min(mod. Destreza, limite) + escudo + outros |
| PV máximo | dado + mod. CON no 1º nível; (dado/2 + 1) + mod. CON nos demais; + `pv_bonus`; mínimo 1 |

Fora desta versão: espaços de magia, classes e raças como listas de opções, ataques de armas. Entram com o formato 2 da definição.

Contém material do System Reference Document 5.1 (SRD 5.1) da Wizards of the Coast LLC, licenciado sob a [Creative Commons Attribution 4.0](https://creativecommons.org/licenses/by/4.0/legalcode).

## Chaves calculadas

### Gerais

| Chave | O que é |
| --- | --- |
| `nivel` | Nível total do personagem |
| `bonus_proficiencia` | Bônus de proficiência |
| `iniciativa` | Bônus de iniciativa |
| `ca` | Classe de armadura |
| `deslocamento` | Deslocamento em metros |
| `percepcao_passiva` | 10 + Percepção |
| `pv_max` | PV máximo |
| `dados_de_vida_max` | Total de dados de vida |

### Atributos

Para cada atributo (`forca`, `destreza`, `constituicao`, `inteligencia`, `sabedoria`, `carisma`) existem três chaves:

| Padrão | Exemplo | O que é |
| --- | --- | --- |
| `<atributo>` | `forca` | Valor do atributo |
| `mod_<atributo>` | `mod_forca` | Modificador: ⌊(valor − 10) / 2⌋ |
| `salvaguarda_<atributo>` | `salvaguarda_forca` | Bônus do teste de resistência |

### Perícias

Bônus total (modificador + proficiência, quando houver):

`acrobacia`, `arcanismo`, `atletismo`, `atuacao`, `enganacao`, `furtividade`, `historia`, `intimidacao`, `intuicao`, `investigacao`, `lidar_com_animais`, `medicina`, `natureza`, `percepcao`, `persuasao`, `prestidigitacao`, `religiao`, `sobrevivencia`

## Reservado para depois

| Padrão | Uso previsto |
| --- | --- |
| `recurso_max_<nome>` | Máximo de um recurso (ex.: `recurso_max_espacos_magia_1`) |
| `ataque_<arma>` / `dano_<arma>` | Bônus de ataque e de dano de uma arma |
