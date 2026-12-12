import type { Rolagem } from '../api.ts'

export type Critico = 'acerto' | 'falha' | null

/** 20 ou 1 natural no d20 que valeu. */
export function criticoDe(rolagem: Rolagem): Critico {
  const d20 = rolagem.dadosRolados.filter((g) => g.lados === 20 && g.escolhidos.length === 1)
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
  descartado: boolean
}

/** Todos os dados da rolagem em sequência, marcando o que a vantagem ou desvantagem descartou. */
export function dadosNaMesa(rolagem: Rolagem): DadoNaMesa[] {
  return rolagem.dadosRolados.flatMap((grupo) => {
    const restantes = [...grupo.escolhidos]
    return grupo.valores.map((valor) => {
      const posicao = restantes.indexOf(valor)
      if (posicao >= 0) {
        restantes.splice(posicao, 1)
      }
      return { lados: grupo.lados, valor, descartado: posicao < 0 }
    })
  })
}
