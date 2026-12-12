// Geometria dos dados de RPG. Todo dado justo tem faces à mesma distância do centro,
// então basta a direção de cada face: os vértices saem do encontro de três planos.

export type Vetor = [number, number, number]
/** Linhas = eixos: aplicar(m, v) gira v. */
export type Matriz = [Vetor, Vetor, Vetor]

export interface Face {
  vertices: Vetor[]
  normal: Vetor
  centro: Vetor
  /** Direção "para cima" do número na face. */
  cima: Vetor
  /** Distância do centro à aresta mais próxima: o espaço que o número tem. */
  folga: number
}

const FI = (1 + Math.sqrt(5)) / 2

const soma = (a: Vetor, b: Vetor): Vetor => [a[0] + b[0], a[1] + b[1], a[2] + b[2]]
const menos = (a: Vetor, b: Vetor): Vetor => [a[0] - b[0], a[1] - b[1], a[2] - b[2]]
const vezes = (a: Vetor, k: number): Vetor => [a[0] * k, a[1] * k, a[2] * k]
const escalar = (a: Vetor, b: Vetor) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
export const vetorial = (a: Vetor, b: Vetor): Vetor => [
  a[1] * b[2] - a[2] * b[1],
  a[2] * b[0] - a[0] * b[2],
  a[0] * b[1] - a[1] * b[0],
]
const tamanho = (a: Vetor) => Math.hypot(...a)
const unitario = (a: Vetor): Vetor => vezes(a, 1 / tamanho(a))

const SINAIS = [1, -1]

function normais(lados: number): Vetor[] {
  switch (lados) {
    case 4:
      return [[1, 1, 1], [1, -1, -1], [-1, 1, -1], [-1, -1, 1]]
    case 6:
      return [[0, 0, 1], [1, 0, 0], [0, 1, 0], [-1, 0, 0], [0, -1, 0], [0, 0, -1]]
    case 8:
      return SINAIS.flatMap((x) => SINAIS.flatMap((y) => SINAIS.map((z): Vetor => [x, y, z])))
    case 10:
      return Array.from({ length: 10 }, (_, i): Vetor => {
        const angulo = (i * Math.PI) / 5
        return [Math.cos(angulo), Math.sin(angulo), i % 2 === 0 ? 0.85 : -0.85]
      })
    case 12:
      return SINAIS.flatMap((a) =>
        SINAIS.flatMap((b): Vetor[] => [[0, a, b * FI], [a, b * FI, 0], [b * FI, 0, a]]),
      )
    default:
      return [
        ...SINAIS.flatMap((x) => SINAIS.flatMap((y) => SINAIS.map((z): Vetor => [x, y, z]))),
        ...SINAIS.flatMap((a) =>
          SINAIS.flatMap((b): Vetor[] => [[0, a / FI, b * FI], [a / FI, b * FI, 0], [b * FI, 0, a / FI]]),
        ),
      ]
  }
}

/** Formato do dado na tela: um d3 usa o cubo, um d100 usa o d10, o resto vira d20. */
export function formatoDoDado(lados: number): number {
  if (lados === 100) {
    return 10
  }
  if (lados <= 3) {
    return 6
  }
  return [4, 6, 8, 10, 12].includes(lados) ? lados : 20
}

const cache = new Map<number, Face[]>()

export function facesDoDado(lados: number): Face[] {
  const pronto = cache.get(lados)
  if (pronto) {
    return pronto
  }
  const ns = normais(lados).map(unitario)
  const vertices: Vetor[] = []
  for (let i = 0; i < ns.length; i++) {
    for (let j = i + 1; j < ns.length; j++) {
      for (let k = j + 1; k < ns.length; k++) {
        const det = escalar(ns[i], vetorial(ns[j], ns[k]))
        if (Math.abs(det) < 1e-6) {
          continue
        }
        const ponto = vezes(
          soma(soma(vetorial(ns[j], ns[k]), vetorial(ns[k], ns[i])), vetorial(ns[i], ns[j])),
          1 / det,
        )
        const dentro = ns.every((n) => escalar(n, ponto) <= 1 + 1e-6)
        if (dentro && !vertices.some((v) => tamanho(menos(v, ponto)) < 1e-5)) {
          vertices.push(ponto)
        }
      }
    }
  }
  const raio = Math.max(...vertices.map(tamanho))

  const faces = ns.map((normal): Face => {
    const daFace = vertices.filter((v) => Math.abs(escalar(normal, v) - 1) < 1e-5).map((v) => vezes(v, 1 / raio))
    const centro = vezes(daFace.reduce(soma, [0, 0, 0]), 1 / daFace.length)
    const eixoX = unitario(menos(daFace[0], centro))
    const eixoY = vetorial(normal, eixoX)
    const angulo = (v: Vetor) => Math.atan2(escalar(menos(v, centro), eixoY), escalar(menos(v, centro), eixoX))
    const ordenados = [...daFace].sort((a, b) => angulo(a) - angulo(b))
    const maisLonge = [...ordenados].sort((a, b) => tamanho(menos(b, centro)) - tamanho(menos(a, centro)))[0]
    const meiaAresta = vezes(soma(ordenados[0], ordenados[1]), 0.5)
    const folga = Math.min(
      ...ordenados.map((v, i) => {
        const proximo = ordenados[(i + 1) % ordenados.length]
        const aresta = unitario(menos(proximo, v))
        return tamanho(vetorial(menos(centro, v), aresta))
      }),
    )
    return {
      vertices: ordenados,
      normal,
      centro,
      cima: unitario(menos(ordenados.length === 4 && lados === 6 ? meiaAresta : maisLonge, centro)),
      folga,
    }
  })
  cache.set(lados, faces)
  return faces
}

export function aplicar(m: Matriz, v: Vetor): Vetor {
  return [escalar(m[0], v), escalar(m[1], v), escalar(m[2], v)]
}

export function multiplicar(a: Matriz, b: Matriz): Matriz {
  const colunas = [0, 1, 2].map((c): Vetor => [b[0][c], b[1][c], b[2][c]])
  return a.map((linha) => colunas.map((coluna) => escalar(linha, coluna))) as Matriz
}

export function girar(eixo: Vetor, angulo: number): Matriz {
  const [x, y, z] = unitario(eixo)
  const c = Math.cos(angulo)
  const s = Math.sin(angulo)
  const t = 1 - c
  return [
    [t * x * x + c, t * x * y - s * z, t * x * z + s * y],
    [t * x * y + s * z, t * y * y + c, t * y * z - s * x],
    [t * x * z - s * y, t * y * z + s * x, t * z * z + c],
  ]
}

/** Orientação em que a face olha para quem está na mesa, com uma leve inclinação. */
export function deFrente(face: Face): Matriz {
  const direita = vetorial(face.cima, face.normal)
  const reta: Matriz = [direita, face.cima, face.normal]
  return multiplicar(multiplicar(girar([1, 0, 0], 0.13), girar([0, 1, 0], -0.16)), reta)
}
