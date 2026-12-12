import { Dado3D } from './Dado3D.tsx'
import { DadoGirando } from './DadoGirando.tsx'
import type { EstiloVisual } from './estilos.ts'
import { useDados3D } from './preferencia3d.ts'

interface Props {
  lados: number
  valor: number
  estilo: EstiloVisual
  destaque?: 'acerto' | 'falha'
  tamanho: number
  animar: boolean
  atrasoMs?: number
  duracaoMs: number
  descartado?: boolean
  /** Força o desenho (prévia lado a lado em "Meus dados"). */
  modo?: '2d' | '3d'
}

/** Dados que existem em 3D; os outros (d2, d3...) seguem no desenho 2D. */
const LADOS_3D = new Set([4, 6, 8, 10, 12, 20, 100])

/** Um dado na tela: em 3D, se a pessoa quer e o navegador aguenta; senão, no desenho 2D. */
export function Dado({ modo, ...props }: Props) {
  const { escolhido, disponivel } = useDados3D()
  const em3D = (modo ? modo === '3d' : escolhido) && disponivel && LADOS_3D.has(props.lados)
  return em3D ? <Dado3D {...props} /> : <DadoGirando {...props} />
}
