import type { EstiloDeDado } from '../api.ts'

/** Os estilos que cada pessoa escolhe, mais o visual exclusivo do dado de pavor. */
export type EstiloVisual = EstiloDeDado | 'pavor'

export interface OpcaoDeEstilo {
  valor: EstiloDeDado
  nome: string
  descricao: string
}

export const ESTILOS: OpcaoDeEstilo[] = [
  { valor: 'nanquim', nome: 'Nanquim', descricao: 'Lápis-lazúli com números em ouro, o padrão do Grimorium.' },
  { valor: 'classico', nome: 'Clássico', descricao: 'Preto liso com números vermelhos.' },
  { valor: 'galaxia', nome: 'Galáxia', descricao: 'Roxo translúcido com brilho e números dourados.' },
  { valor: 'ornamentado-amarelo', nome: 'Ornamentado amarelo', descricao: 'Faces gravadas em amarelo, arestas pretas.' },
  { valor: 'ornamentado-vermelho', nome: 'Ornamentado vermelho', descricao: 'Faces gravadas em vermelho, arestas pretas.' },
  { valor: 'ornamentado-azul', nome: 'Ornamentado azul', descricao: 'Faces gravadas em azul, arestas pretas.' },
  { valor: 'ornamentado-verde', nome: 'Ornamentado verde', descricao: 'Faces gravadas em verde, arestas pretas.' },
  { valor: 'entalhe', nome: 'Entalhe', descricao: 'Preto com gravação branca: filetes, raios e losangos.' },
]

/**
 * Como pintar cada estilo. Cores fixas (não seguem o tema) porque imitam dados físicos;
 * o nanquim lê as variáveis do tema para continuar igual ao resto do site.
 */
export interface Pintura {
  /** Cor do corpo, ou duas cores para um degradê (metal, galáxia). */
  corpo: string | [string, string]
  aresta: string
  /** Espessura da aresta, em fração do tamanho do dado. */
  espessuraAresta: number
  numero: string
  /** Contorno do número, para ler sobre fundos com textura. */
  contornoNumero?: string
  /** Disco atrás do número (ornamentado e pavor). */
  disco?: string
  /** Anel tracejado em volta do disco. */
  anel?: string
  /** Pontos de brilho espalhados pela face (galáxia). */
  brilho?: string
  /** Respingos na face (pavor). */
  respingo?: string
  /** Quanto a luz e a sombra marcam as faces (0 a 1). */
  relevo: number
  fonte: 'titulo' | 'texto'
}

type Token = (nome: string) => string

const ornamentado = (cor: string): Pintura => ({
  corpo: cor,
  aresta: '#0b0b0d',
  espessuraAresta: 0.032,
  numero: cor,
  disco: '#0b0b0d',
  anel: '#0b0b0d',
  relevo: 0.55,
  fonte: 'titulo',
})

export function pinturaDe(estilo: EstiloVisual, token: Token): Pintura {
  switch (estilo) {
    case 'classico':
      return { corpo: '#141416', aresta: '#2c2c31', espessuraAresta: 0.012, numero: '#e3342b', relevo: 0.9, fonte: 'texto' }
    case 'galaxia':
      return {
        corpo: ['#2a0d45', '#7b1f9e'],
        aresta: '#b28bd0',
        espessuraAresta: 0.01,
        numero: '#f0c45a',
        brilho: '#f3e6ff',
        relevo: 0.7,
        fonte: 'texto',
      }
    case 'ornamentado-amarelo':
      return ornamentado('#e6b21d')
    case 'ornamentado-vermelho':
      return ornamentado('#c8283f')
    case 'ornamentado-azul':
      return ornamentado('#1f8fd8')
    case 'ornamentado-verde':
      return ornamentado('#2fb34a')
    case 'entalhe':
      return {
        corpo: '#0d0d10',
        aresta: '#e9e6df',
        espessuraAresta: 0.012,
        numero: '#f2efe8',
        anel: '#e9e6df',
        relevo: 0.8,
        fonte: 'titulo',
      }
    case 'pavor':
      return {
        corpo: ['#e4e4e6', '#6a6a70'],
        aresta: '#1d1d21',
        espessuraAresta: 0.03,
        numero: '#d9d9dc',
        contornoNumero: '#111114',
        disco: '#1d1d21',
        anel: '#9a9aa0',
        respingo: '#b3121c',
        relevo: 0.8,
        fonte: 'titulo',
      }
    default:
      return {
        corpo: token('lapis'),
        aresta: token('ouro'),
        espessuraAresta: 0.008,
        numero: token('ouro-claro'),
        relevo: 1,
        fonte: 'titulo',
      }
  }
}

/** Números pseudoaleatórios estáveis por face: o brilho e os respingos não "piscam" a cada quadro. */
export function sementeira(semente: number) {
  let s = (semente * 2654435761) >>> 0
  return () => {
    s ^= s << 13
    s ^= s >>> 17
    s ^= s << 5
    return ((s >>> 0) % 10000) / 10000
  }
}
