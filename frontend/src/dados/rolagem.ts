import type { Rolagem } from '../api.ts'

export type Critico = 'acerto' | 'falha' | null

/** 20 ou 1 natural no d20 que valeu. */
export function criticoDe(rolagem: Rolagem): Critico {
  const d20 = rolagem.dadosRolados.filter((g) => !g.pavor && g.lados === 20 && g.escolhidos.length === 1)
  if (d20.length !== 1) {
    return null
  }
  if (d20[0].escolhidos[0] === 20) {
    return 'acerto'
  }
  return d20[0].escolhidos[0] === 1 ? 'falha' : null
}

export interface DadoNaMesa {
  lados: number
  valor: number
  /** Descartado pela vantagem/desvantagem ou anulado pelo dado de pavor. */
  descartado: boolean
  pavor: boolean
}

/** Todos os dados da rolagem em sequência, marcando o que foi descartado ou anulado. */
export function dadosNaMesa(rolagem: Rolagem): DadoNaMesa[] {
  return rolagem.dadosRolados.flatMap((grupo): DadoNaMesa[] => {
    if (grupo.pavor) {
      return grupo.valores.map((valor) => ({ lados: grupo.lados, valor, descartado: false, pavor: true }))
    }
    const restantes = [...grupo.escolhidos]
    return grupo.valores.map((valor) => {
      const posicao = restantes.indexOf(valor)
      if (posicao >= 0) {
        restantes.splice(posicao, 1)
      }
      return { lados: grupo.lados, valor, descartado: posicao < 0, pavor: false }
    })
  })
}

export interface ResultadoDoPavor {
  valor: number
  anulados: number
  /** Anulou todos os dados do teste: falha crítica. */
  anulouTudo: boolean
  /** Rolou 1: o efeito de medo termina. */
  venceu: boolean
}

/** O que o dado de pavor fez nesta rolagem, ou null se não houve dado de pavor. */
export function pavorDe(rolagem: Rolagem): ResultadoDoPavor | null {
  const grupo = rolagem.dadosRolados.find((g) => g.pavor)
  if (!grupo) {
    return null
  }
  const dosTestes = rolagem.dadosRolados.filter((g) => !g.pavor)
  const total = dosTestes.reduce((n, g) => n + g.valores.length, 0)
  const mantidos = dosTestes.reduce((n, g) => n + g.escolhidos.length, 0)
  return { valor: grupo.valores[0], anulados: total - mantidos, anulouTudo: total > 0 && mantidos === 0, venceu: grupo.valores[0] === 1 }
}
