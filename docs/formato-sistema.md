# Formato de definição de sistema (formato 1)

Um sistema de RPG no Grimorium é um arquivo JSON. O site lê esse arquivo e monta as fichas, os cálculos e os recursos sem nenhum código específico do sistema.

## Estrutura

| Propriedade | Obrigatória | O que é |
| --- | --- | --- |
| `formato` | sim | Versão do formato. Hoje: `1` |
| `id` | sim | Identificador estável: 2 a 40 caracteres, letras minúsculas, números e hífen (ex.: `dnd5e`) |
| `nome` | sim | Nome exibido (até 80 caracteres) |
| `versao` | sim | Versão da sua definição, no formato `1.0.0` |
| `descricao` | não | Texto livre |
| `grupos` | não | Seções da ficha |
| `campos` | sim (≥ 1) | Valores que o jogador preenche |
| `derivados` | não | Valores calculados por fórmula |
| `recursos` | não | Coisas que se gastam e recuperam na sessão |

Propriedades desconhecidas são recusadas, para pegar erros de digitação.

### Chaves

Campos, derivados, recursos e grupos têm uma `chave`: letras minúsculas sem acento, números e `_`, começando por letra (ex.: `mod_forca`). Campos e derivados compartilham o mesmo espaço de nomes, então uma chave não pode se repetir entre eles.

Palavras reservadas: o prefixo `recurso_max_`, os nomes das funções e `true`/`false`.

### `grupos`

```json
{ "chave": "atributos", "rotulo": "Atributos" }
```

Campos e derivados podem citar um grupo em `"grupo"`. O grupo precisa estar declarado.

### `campos`

```json
{ "chave": "forca", "rotulo": "Força", "tipo": "inteiro", "padrao": 10, "min": 1, "max": 30, "grupo": "atributos" }
{ "chave": "prof_atletismo", "rotulo": "Proficiente em Atletismo", "tipo": "booleano", "padrao": false }
```

| Propriedade | Obrigatória | O que é |
| --- | --- | --- |
| `tipo` | sim | `inteiro` ou `booleano` |
| `padrao` | não | Valor inicial; precisa ser do tipo do campo e estar entre `min` e `max` |
| `min`, `max` | não | Só para `inteiro` |

### `derivados`

```json
{ "chave": "mod_forca", "rotulo": "Modificador de Força", "formula": "floor((forca - 10) / 2)", "grupo": "atributos" }
```

Uma fórmula pode usar qualquer campo ou derivado, inclusive um declarado mais abaixo. Dependências circulares (`a` usa `b`, que usa `a`) serão detectadas pelo avaliador (issue #6).

### `recursos`

```json
{ "chave": "pv", "rotulo": "Pontos de vida", "maximo": "pv_max" }
```

`maximo` é uma fórmula. O valor calculado aparece na ficha como `recurso_max_<chave>` (ex.: `recurso_max_pv`). O valor atual (quanto foi gasto) não fica na definição: é estado da sessão.

## Fórmulas

- Operadores: `+ - * /`, parênteses, comparações (`< <= > >= == !=`) e lógicos (`&& || !`)
- Funções: `floor`, `ceil`, `round`, `min`, `max`, `abs` e `IF(condição, se_verdadeiro, se_falso)`
- Campos booleanos podem ser usados como condição: `IF(prof_atletismo, bonus_proficiencia, 0)`

A validação de agora garante que toda variável e função citada existe. O cálculo e a sintaxe completa entram com o avaliador (issue #6).

## Exemplo completo

Recorte mínimo do D&D 5e, também usado nos testes (`backend/src/test/resources/sistemas/exemplo-minimo.json`):

```json
{
  "formato": 1,
  "id": "exemplo",
  "nome": "Sistema de exemplo",
  "versao": "1.0.0",
  "grupos": [
    { "chave": "atributos", "rotulo": "Atributos" },
    { "chave": "pericias", "rotulo": "Perícias" }
  ],
  "campos": [
    { "chave": "nivel", "rotulo": "Nível", "tipo": "inteiro", "padrao": 1, "min": 1, "max": 20 },
    { "chave": "forca", "rotulo": "Força", "tipo": "inteiro", "padrao": 10, "min": 1, "max": 30, "grupo": "atributos" },
    { "chave": "constituicao", "rotulo": "Constituição", "tipo": "inteiro", "padrao": 10, "min": 1, "max": 30, "grupo": "atributos" },
    { "chave": "prof_atletismo", "rotulo": "Proficiente em Atletismo", "tipo": "booleano", "padrao": false, "grupo": "pericias" },
    { "chave": "pv_por_nivel", "rotulo": "PV por nível (média do dado)", "tipo": "inteiro", "padrao": 6, "min": 1, "max": 12 }
  ],
  "derivados": [
    { "chave": "atletismo", "rotulo": "Atletismo", "formula": "mod_forca + IF(prof_atletismo, bonus_proficiencia, 0)", "grupo": "pericias" },
    { "chave": "mod_forca", "rotulo": "Modificador de Força", "formula": "floor((forca - 10) / 2)", "grupo": "atributos" },
    { "chave": "mod_constituicao", "rotulo": "Modificador de Constituição", "formula": "floor((constituicao - 10) / 2)", "grupo": "atributos" },
    { "chave": "bonus_proficiencia", "rotulo": "Bônus de proficiência", "formula": "2 + floor((nivel - 1) / 4)" },
    { "chave": "pv_max", "rotulo": "PV máximo", "formula": "max(1, nivel * (pv_por_nivel + mod_constituicao))" }
  ],
  "recursos": [
    { "chave": "pv", "rotulo": "Pontos de vida", "maximo": "pv_max" },
    { "chave": "dados_de_vida", "rotulo": "Dados de vida", "maximo": "nivel" }
  ]
}
```

## Erros

Uma definição inválida é recusada com **todos** os problemas de uma vez, cada um com o caminho no JSON:

```json
{
  "detail": "A definição do sistema tem problemas.",
  "erros": [
    { "caminho": "derivados[1].formula", "mensagem": "\"forcaa\" não é um campo nem um derivado deste sistema." },
    { "caminho": "campos[3].padrao", "mensagem": "O padrão de um campo booleano precisa ser true ou false." }
  ]
}
```

## Ainda não suportado (próximas versões do formato)

| Recurso | Quando |
| --- | --- |
| Condições com efeito automático | Fase 2 |
| Progressão por nível (escolhas guiadas) | Fase 2 |
| Campos de texto e listas de opções (classe, raça) | Quando a ficha precisar |
