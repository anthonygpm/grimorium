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
| `dadoDePavor` | não | Dado que anula os menores nos testes (ver abaixo) |
| `critico` | não | Regra de crítico dos testes (ver abaixo) |
| `personagens` | não | Personagens prontos (ver abaixo) |

Propriedades desconhecidas são recusadas, para pegar erros de digitação.

### Chaves

Campos, derivados, recursos e grupos têm uma `chave`: letras minúsculas sem acento, números e `_`, começando por letra (ex.: `mod_forca`). Campos e derivados compartilham o mesmo espaço de nomes, então uma chave não pode se repetir entre eles.

Palavras reservadas: o prefixo `recurso_max_`, os nomes das funções e `true`, `false`, `null`, `pi`, `e`.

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
| `rolagem` | não | Como a aba "Da ficha" rola o campo (veja [Rolagem](#rolagem)) |

### `derivados`

```json
{ "chave": "mod_forca", "rotulo": "Modificador de Força", "formula": "floor((forca - 10) / 2)", "grupo": "atributos" }
```

Uma fórmula pode usar qualquer campo ou derivado, inclusive um declarado mais abaixo: o motor calcula na ordem das dependências. Dependências circulares (`a` usa `b`, que usa `a`) são recusadas, com o caminho do ciclo na mensagem.

Derivados também aceitam `rolagem`, como os campos.

### Rolagem

Por padrão, rolar um campo ou derivado na aba **Da ficha** (ou registrá-lo pelo TTS) é `1d20 + valor`, como no D&D. Sistemas que rolam de outro jeito declaram `rolagem`: uma expressão de dados em que `{chave}` vira o valor calculado da ficha.

```json
{ "chave": "luta", "rotulo": "Luta", "tipo": "inteiro", "padrao": 4, "rolagem": "1d{fisico}+1d{luta}" }
{ "chave": "dano_espada", "rotulo": "Dano da espada", "formula": "bonus_espada", "rolagem": "1d8+{bonus_espada}" }
```

Com Físico 8 e Luta 6, rolar "Luta" vira `1d8+1d6`. O bônus extra informado na hora é somado ao fim (`1d8+1d6+2`).

| Regra | Como funciona |
| --- | --- |
| Gramática | A mesma das rolagens: dados (`1d6`, `2d10`) e números, ligados por `+` ou `-`, com pelo menos um dado |
| `{chave}` | Qualquer campo ou derivado do sistema; um valor negativo ajusta o sinal (`1d20+{mod}` com -1 vira `1d20-1`) |
| Aba "Da ficha" | Se o sistema declara alguma `rolagem`, a aba lista **só** o que tem `rolagem`; se não declara nenhuma, mantém a lista do D&D 5e |
| Vantagem/desvantagem | Só para rolagens de um único dado; com mais dados, a opção some |
| Valor que não é dado | Um campo com 0 em `1d{campo}` dá erro na hora de rolar, dizendo como a expressão ficou |

### Dado de pavor

Alguns sistemas rolam um dado extra junto dos testes de quem está com medo. Ele **não soma** e **anula** os dados do teste com resultado menor que o dele (ex.: o dado de pavor do Ordem Paranormal 2).

```json
"dadoDePavor": { "inicial": 6, "recurso": "pd", "custoControlar": 1, "custoAbracar": 5 },
"campos": [
  { "chave": "luta", "rotulo": "Luta", "tipo": "inteiro", "padrao": 4, "rolagem": "1d{fisico}+1d{luta}", "teste": true }
]
```

| Propriedade | Padrão | O que é |
| --- | --- | --- |
| `inicial` | 6 | Faces do dado ao receber o efeito: 4, 6, 8, 10 ou 12 |
| `recurso` | nenhum | Recurso gasto para controlar ou abraçar o pavor (ex.: `pd`). Sem ele, as duas opções não aparecem |
| `custoControlar` | 1 | Custo de cada passo reduzido |
| `custoAbracar` | 5 | Custo para o dado virar dado bônus |
| `campo` | | Obsoleto (o dado ficava num campo da ficha). Aceito e ignorado |

Na mesa:

| Regra | Como funciona |
| --- | --- |
| Quem está com pavor | Fica no estado ao vivo, não na ficha. No card do Grupo, o mestre ou o dono clica em **Aplicar pavor** (dado inicial). Clicar de novo sobe um passo (d6 → d8 → d10 → d12) |
| `"teste": true` | Marca as rolagens em que o dado rola junto. Só vale com `rolagem` |
| Anulação | Cada dado do teste **menor** que o dado de pavor é anulado (empate não anula). Se todos forem anulados, o teste vale 0 (falha crítica) |
| Vencer o pavor | Se o dado de pavor sair 1, o efeito termina e o personagem fica sem o dado |
| Controlar o pavor | Antes do teste, gasta `custoControlar` do recurso por passo para rolar um dado menor, até d4. Vale só naquele teste |
| Abraçar o pavor | Antes do teste, gasta `custoAbracar` do recurso para o dado de pavor somar como dado bônus em vez de anular. Vale só naquele teste |
| Aparência | O dado de pavor tem visual próprio na mesa, e o histórico mostra os dados anulados riscados |
| TTS | Ao registrar um teste com pavor, o último valor informado é o do dado de pavor (já com o controle aplicado) |

### Críticos

Para sistemas cujo crítico não é o 20 natural do d20. Vale só nas rolagens com `"teste": true`:

```json
"critico": { "iguaisMinimo": 6, "falhaTodosUm": true, "descartarMenorCom": 4 }
```

| Propriedade | O que é |
| --- | --- |
| `iguaisMinimo` | Dois ou mais dados iguais com este valor ou mais: **sucesso crítico** |
| `falhaTodosUm` | Todos os dados em 1: **falha crítica** |
| `descartarMenorCom` | Com esta quantidade de dados ou mais, o menor fica de fora da conta |

Os dados anulados pelo dado de pavor **contam** para o crítico, porque o pavor só anula na soma. Por isso um par de 6 é sucesso crítico mesmo que o pavor tenha anulado os dois. O dado de pavor em si não conta, a não ser quando foi abraçado. Sem `critico`, a mesa marca o 20 e o 1 naturais do d20.

### `recursos`

```json
{ "chave": "pv", "rotulo": "Pontos de vida", "maximo": "pv_max" }
```

`maximo` é uma fórmula. O valor calculado aparece na ficha como `recurso_max_<chave>` (ex.: `recurso_max_pv`). O valor atual (quanto foi gasto) não fica na definição: é estado da sessão.

## Fórmulas

- Operadores: `+ - * /`, parênteses, comparações (`< <= > >= == !=`) e lógicos (`&& || !`)
- Funções: `floor`, `ceiling`, `min`, `max`, `abs` e `IF(condição, se_verdadeiro, se_falso)` (maiúsculas ou minúsculas)
- Campos booleanos podem ser usados como condição: `IF(prof_atletismo, bonus_proficiencia, 0)`

Ao importar, o site verifica que toda variável e função citada existe, que a sintaxe é válida e que não há ciclos.

### Regras de cálculo

| Situação | Resultado |
| --- | --- |
| Resultado fracionário | Arredondado **para baixo**, como no D&D e em Ordem Paranormal (`7 / 2` = 3, `-1 / 2` = -1) |
| Resultado verdadeiro/falso (ex.: `forca > 15`) | 1 ou 0 |
| Campo sem valor na ficha | Usa o `padrao`; sem padrão, 0 ou `false` |
| Valor fora de `min`/`max` | Calcula normalmente (o aviso é separado) |
| Divisão por zero | Erro apontando o valor que não pôde ser calculado |

Palavras reservadas, que não podem ser chave: `true`, `false`, `null`, `pi`, `e` e os nomes das funções.

As fórmulas são calculadas pelo [EvalEx](https://github.com/ezylang/EvalEx), que só faz contas e lógica: uma fórmula não consegue executar código no servidor.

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

### Personagens prontos

Aventuras costumam trazer fichas prontas. O sistema pode listá-las em `personagens`, e ao criar uma ficha aparece **Usar personagem pronto**, que preenche o nome e os valores (dá para ajustar antes de salvar) e já traz a foto.

```json
"personagens": [
  {
    "chave": "rhiona",
    "nome": "Rhiona Mac Tuirenn",
    "descricao": "Analista, ferreira, nível 3",
    "valoresBase": { "nivel": 3, "fisico": 10, "luta": 10 },
    "foto": "data:image/webp;base64,UklGR..."
  }
]
```

| Propriedade | Obrigatória | Regra |
| --- | --- | --- |
| `chave` | sim | Única na lista; letras minúsculas, números e `_` |
| `nome` | sim | Até 80 caracteres |
| `descricao` | não | Até 300 caracteres; aparece na lista de escolha |
| `valoresBase` | não | Só campos do sistema, com o tipo certo; os ausentes ficam no padrão |
| `foto` | não | Data URL de PNG, JPEG ou WebP de até 512 KB (uma foto 256×256 em WebP tem uns 10 KB) |

A foto de qualquer ficha também pode ser trocada na mesa (menu "⋯" da ficha → **Adicionar foto**), com recorte quadrado.

## Importar pelo site

Na aba **Sistemas** da tela inicial, qualquer pessoa logada importa um sistema, enviando o arquivo `.json` ou colando o texto. A validação é a mesma descrita em [Erros](#erros), e cada problema aparece na tela com o caminho no JSON.

| Regra | Como funciona |
| --- | --- |
| Quem vê | Todos os usuários do site; qualquer um cria mesa com o sistema |
| Quem altera | Só quem importou. Os sistemas que vêm com o Grimorium (D&D 5e) não mudam pelo site |
| Id | Único no site e fixo: para trocar o id, importe como sistema novo |
| Atualizar | A nova versão vale na hora para as mesas que já usam o sistema |
| Campo removido ou com tipo novo | O site lista as fichas que têm valor nesse campo e pede confirmação; ao confirmar, o valor sai da ficha (o campo volta ao padrão) e a mudança entra no histórico da ficha |
| Arquivar | O sistema some da lista ao criar mesa; as mesas que já usam continuam normais. Dá para desarquivar |
| Tamanho | Até 1 MB por arquivo |

O botão **Baixar JSON** de cada sistema baixa a definição atual, útil como ponto de partida para uma nova versão.

Pela API: `POST /api/sistemas` (importar), `PUT /api/sistemas/{id}` (atualizar; responde `409` com `impactos` quando precisa de confirmação, e aceita `?confirmar=true`) e `PUT /api/sistemas/{id}/arquivado` com `{"arquivado": true}`. Todos recebem a definição como corpo, exceto o último.

> Conteúdo com direitos autorais (ex.: Ordem Paranormal) **não entra no repositório**: importe o JSON direto no site do grupo.

## Ainda não suportado (próximas versões do formato)

| Recurso | Quando |
| --- | --- |
| Condições com efeito automático | Fase 2 |
| Progressão por nível (escolhas guiadas) | Fase 2 |
| Campos de texto e listas de opções (classe, raça) | Quando a ficha precisar |
