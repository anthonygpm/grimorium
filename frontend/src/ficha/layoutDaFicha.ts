// Monta a estrutura da tela da ficha a partir da definição do sistema.
// Nada aqui é específico do D&D: as regras abaixo valem para qualquer sistema
// e só olham para grupos, tipos de campo e quais campos cada fórmula cita.
// (A fórmula é lida só para organizar a tela; o cálculo é sempre do servidor.)

import type { CampoSistema, DefinicaoSistema, DerivadoSistema } from '../api.ts'

export type Linha =
  /** Campo numérico, com o derivado que depende só dele ao lado (ex.: Força e seu modificador). */
  | { tipo: 'inteiro'; campo: CampoSistema; derivadoAoLado: DerivadoSistema | null }
  /** Valor calculado com as marcações que o afetam (ex.: Atletismo com "proficiente" e "especialista"). */
  | { tipo: 'marcado'; derivado: DerivadoSistema; marcadores: CampoSistema[] }
  /** Marcação que nenhum valor calculado do grupo usa. */
  | { tipo: 'booleano'; campo: CampoSistema }
  /** Valor calculado sem campo próprio (ex.: CA, PV máximo). */
  | { tipo: 'valor'; derivado: DerivadoSistema }

export interface Secao {
  chave: string
  rotulo: string
  linhas: Linha[]
}

const IDENTIFICADOR = /[A-Za-z_][A-Za-z0-9_]*/g
const LITERAIS = new Set(['true', 'false', 'null', 'pi', 'e'])

/** Variáveis citadas numa fórmula (ignora funções e literais). */
export function variaveisDaFormula(formula: string): Set<string> {
  const variaveis = new Set<string>()
  for (const encontrado of formula.matchAll(IDENTIFICADOR)) {
    const nome = encontrado[0]
    const depois = formula.slice((encontrado.index ?? 0) + nome.length).trimStart()
    if (!depois.startsWith('(') && !LITERAIS.has(nome)) {
      variaveis.add(nome)
    }
  }
  return variaveis
}

function montarSecao(chave: string, rotulo: string, campos: CampoSistema[], derivados: DerivadoSistema[]): Secao {
  const booleanos = new Map(campos.filter((c) => c.tipo === 'booleano').map((c) => [c.chave, c]))
  const inteiros = new Map(campos.filter((c) => c.tipo === 'inteiro').map((c) => [c.chave, c]))
  const booleanosUsados = new Set<string>()
  const aoLado = new Map<string, DerivadoSistema>()
  const marcados: Linha[] = []
  const valores: Linha[] = []

  for (const derivado of derivados) {
    const variaveis = [...variaveisDaFormula(derivado.formula)]
    // Na ordem em que os campos aparecem na definição (ex.: "proficiente" antes de "especialista").
    const marcadores = [...booleanos.values()].filter((campo) => variaveis.includes(campo.chave))
    if (marcadores.length > 0) {
      marcadores.forEach((m) => booleanosUsados.add(m.chave))
      marcados.push({ tipo: 'marcado', derivado, marcadores })
      continue
    }
    // Fica ao lado do campo só o derivado que depende exclusivamente dele (ex.: modificador de Força).
    if (variaveis.length === 1 && inteiros.has(variaveis[0]) && !aoLado.has(variaveis[0])) {
      aoLado.set(variaveis[0], derivado)
      continue
    }
    valores.push({ tipo: 'valor', derivado })
  }

  const linhas: Linha[] = [
    ...[...inteiros.values()].map((campo): Linha => ({
      tipo: 'inteiro',
      campo,
      derivadoAoLado: aoLado.get(campo.chave) ?? null,
    })),
    ...marcados,
    ...[...booleanos.values()]
      .filter((campo) => !booleanosUsados.has(campo.chave))
      .map((campo): Linha => ({ tipo: 'booleano', campo })),
    ...valores,
  ]
  return { chave, rotulo, linhas }
}

/** Seções na ordem dos grupos do sistema; o que não tem grupo vai para "Outros". */
export function montarLayout(definicao: DefinicaoSistema): Secao[] {
  const secoes = definicao.grupos.map((grupo) =>
    montarSecao(
      grupo.chave,
      grupo.rotulo,
      definicao.campos.filter((c) => c.grupo === grupo.chave),
      definicao.derivados.filter((d) => d.grupo === grupo.chave),
    ),
  )
  const semGrupo = montarSecao(
    '_outros',
    'Outros',
    definicao.campos.filter((c) => !c.grupo),
    definicao.derivados.filter((d) => !d.grupo),
  )
  return [...secoes, semGrupo].filter((secao) => secao.linhas.length > 0)
}

/** Valor que o campo tem na ficha: o informado, senão o padrão do sistema. */
export function valorDoCampo(campo: CampoSistema, valores: Record<string, number | boolean>): number | boolean {
  const informado = valores[campo.chave]
  if (informado !== undefined) {
    return informado
  }
  if (campo.padrao !== null && campo.padrao !== undefined) {
    return campo.padrao
  }
  return campo.tipo === 'booleano' ? false : 0
}

export function comSinal(valor: number | undefined): string {
  if (valor === undefined) {
    return '—'
  }
  return valor >= 0 ? `+${valor}` : `${valor}`
}
