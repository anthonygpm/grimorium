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

Hoje a implementação é `CalculadoraDeFichaFalsa`: qualquer `fichaId` devolve o mesmo guerreiro nível 5. A calculadora real (#11), que usa o `AvaliadorDeFicha` com a definição do D&D 5e (#7), a substitui sem mudar quem consome.

## Gerais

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

## Atributos

Para cada atributo (`forca`, `destreza`, `constituicao`, `inteligencia`, `sabedoria`, `carisma`) existem três chaves:

| Padrão | Exemplo | O que é |
| --- | --- | --- |
| `<atributo>` | `forca` | Valor do atributo |
| `mod_<atributo>` | `mod_forca` | Modificador: ⌊(valor − 10) / 2⌋ |
| `salvaguarda_<atributo>` | `salvaguarda_forca` | Bônus do teste de resistência |

## Perícias

Bônus total (modificador + proficiência, quando houver):

`acrobacia`, `arcanismo`, `atletismo`, `atuacao`, `enganacao`, `furtividade`, `historia`, `intimidacao`, `intuicao`, `investigacao`, `lidar_com_animais`, `medicina`, `natureza`, `percepcao`, `persuasao`, `prestidigitacao`, `religiao`, `sobrevivencia`

## Reservado para depois

| Padrão | Uso previsto |
| --- | --- |
| `recurso_max_<nome>` | Máximo de um recurso (ex.: `recurso_max_espacos_magia_1`) |
| `ataque_<arma>` / `dano_<arma>` | Bônus de ataque e de dano de uma arma |
