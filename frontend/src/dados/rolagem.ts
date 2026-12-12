import type { Rolagem } from '../api.ts'

export type Critico = 'acerto' | 'falha' | null

/** Crítico pela regra do sistema (vem do servidor) ou, sem ela, 20 ou 1 natural no d20 que valeu. */
export function criticoDe(rolagem: Rolagem): Critico {
  if (rolagem.critico) {
    return rolagem.critico === 'SUCESSO' ? 'acerto' : 'falha'
  }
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

/** Texto do crítico para a bandeja. */
export function rotuloDoCritico(rolagem: Rolagem, critico: Critico): string | null {
  if (!critico) {
    return null
  }
  if (rolagem.critico) {
    return critico === 'acerto' ? 'Sucesso crítico!' : 'Falha crítica'
  }
  return critico === 'acerto' ? '20 natural!' : '1 natural'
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
  lados: number
  /** Virou dado bônus (Abraçar o Pavor): somou em vez de anular. */
  abracado: boolean
  /** Passos que desceu neste teste (Controlar o Pavor). */
  passos: number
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
  const abracado = rolagem.pavorAbracado === true
  return {
    valor: grupo.valores[0],
    lados: grupo.lados,
    abracado,
    passos: rolagem.pavorPassos ?? 0,
    anulados: total - mantidos,
    anulouTudo: !abracado && total > 0 && mantidos === 0,
    venceu: rolagem.pavorVencido ?? (!abracado && grupo.valores[0] === 1),
  }
}
