/** Número estável a partir de um texto: o mesmo nome sempre ganha a mesma capitular. */
export function semente(texto: string): number {
  let h = 2166136261
  for (let i = 0; i < texto.length; i++) {
    h = Math.imul(h ^ texto.charCodeAt(i), 16777619)
  }
  return h >>> 0
}

const TINTAS = ['lapis', 'verdete', 'vermelhao', 'murice'] as const

export type Tinta = (typeof TINTAS)[number] | 'carvao'

export function tintaDe(nome: string): Tinta {
  return TINTAS[(semente(nome) >>> 9) % TINTAS.length]
}

/** Para listas lado a lado: vizinhas nunca repetem a tinta, e a de cada uma não muda quando entra outra no início. */
export function tintaNaFila(indice: number, total: number): Tinta {
  return TINTAS[(total - 1 - indice) % TINTAS.length]
}

/** Primeira letra que identifica o nome, pulando artigos ("A Mina Perdida" vira M). */
export function letraDe(nome: string): string {
  const palavras = nome.trim().split(/\s+/)
  const principal = palavras.length > 1 && /^(o|a|os|as|um|uma|the)$/i.test(palavras[0]) ? palavras[1] : palavras[0]
  return (principal?.match(/[\p{L}\p{N}]/u)?.[0] ?? 'G').toUpperCase()
}
