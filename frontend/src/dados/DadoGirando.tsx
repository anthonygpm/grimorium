import { useEffect, useRef } from 'react'

import { aplicar, deFrente, facesDoDado, formatoDoDado, girar, multiplicar, vetorial, type Vetor } from './poliedro.ts'

export type CorDoDado = 'lapis' | 'ouro' | 'vermelhao' | 'murice'

interface Props {
  lados: number
  valor: number
  cor: CorDoDado
  tamanho: number
  animar: boolean
  atrasoMs?: number
  duracaoMs: number
  descartado?: boolean
}

const suavizar = (t: number) => 1 - (1 - t) ** 3
const LUZ: Vetor = [-0.42, 0.62, 0.66]

/** Um dado em 3D de verdade (sem biblioteca), que gira e para com o resultado de frente. */
export function DadoGirando({ lados, valor, cor, tamanho, animar, atrasoMs = 0, duracaoMs, descartado }: Props) {
  const tela = useRef<HTMLCanvasElement>(null)

  useEffect(() => {
    const canvas = tela.current
    const ctx = canvas?.getContext('2d')
    if (!canvas || !ctx) {
      return
    }
    const densidade = Math.min(2, window.devicePixelRatio || 1)
    canvas.width = tamanho * densidade
    canvas.height = tamanho * densidade

    const estilo = getComputedStyle(canvas)
    const token = (nome: string) => estilo.getPropertyValue(`--color-${nome}`).trim()
    const corpo = token(cor)
    const numero = token(cor === 'ouro' ? 'ouro-tinta' : 'ouro-claro')
    const aresta = token(cor === 'ouro' ? 'ouro-tinta' : 'ouro')
    const sombra = token('sombra')
    const luz = token('luz')
    const fonte = estilo.getPropertyValue('--font-display')

    const formato = formatoDoDado(lados)
    const faces = facesDoDado(formato)
    const final = deFrente(faces[0])
    const eixo: Vetor = [Math.random() - 0.3, Math.random() + 0.4, Math.random() - 0.5]
    const voltas = 11 + Math.random() * 5
    const lado = Math.random() > 0.5 ? 1 : -1
    const raio = tamanho * 0.43

    function desenhar(t: number) {
      if (!ctx) {
        return
      }
      const falta = 1 - suavizar(t)
      const giro = multiplicar(girar(eixo, voltas * falta), final)
      const quique = Math.abs(Math.cos(t * Math.PI * 2.5)) * (1 - t) ** 2
      const cx = tamanho / 2 + lado * falta * tamanho * 0.18
      const cy = tamanho / 2 - quique * tamanho * 0.2
      const r = raio * (1 - quique * 0.12)

      ctx.setTransform(densidade, 0, 0, densidade, 0, 0)
      ctx.clearRect(0, 0, tamanho, tamanho)
      ctx.lineJoin = 'round'

      faces.forEach((face, indice) => {
        const normal = aplicar(giro, face.normal)
        if (normal[2] <= 0.02) {
          return
        }
        ctx.setTransform(densidade, 0, 0, densidade, 0, 0)
        ctx.beginPath()
        for (const v of face.vertices) {
          const [x, y] = aplicar(giro, v)
          ctx.lineTo(cx + x * r, cy - y * r)
        }
        ctx.closePath()
        ctx.globalAlpha = 1
        ctx.fillStyle = corpo
        ctx.fill()
        const brilho = normal[0] * LUZ[0] + normal[1] * LUZ[1] + normal[2] * LUZ[2]
        ctx.globalAlpha = brilho > 0.72 ? (brilho - 0.72) * 0.6 : (0.72 - brilho) * 0.62
        ctx.fillStyle = brilho > 0.72 ? luz : sombra
        ctx.fill()
        ctx.globalAlpha = cor === 'ouro' ? 0.5 : 0.75
        ctx.strokeStyle = aresta
        ctx.lineWidth = Math.max(1, tamanho / 130)
        ctx.stroke()

        const texto = String(indice === 0 ? valor : ((valor + indice * 7) % formato) + 1)
        const centro = aplicar(giro, face.centro)
        const cima = aplicar(giro, face.cima)
        const direita = aplicar(giro, vetorial(face.cima, face.normal))
        const corpoDoTexto = face.folga * r * (texto.length > 2 ? 0.9 : 1.34)
        ctx.globalAlpha = indice === 0 ? 1 : 0.38
        ctx.fillStyle = numero
        ctx.font = `700 ${corpoDoTexto}px ${fonte}`
        ctx.textAlign = 'center'
        ctx.textBaseline = 'alphabetic'
        ctx.setTransform(
          direita[0] * densidade,
          -direita[1] * densidade,
          -cima[0] * densidade,
          cima[1] * densidade,
          (cx + centro[0] * r) * densidade,
          (cy - centro[1] * r) * densidade,
        )
        const medida = ctx.measureText(texto)
        ctx.fillText(texto, 0, (medida.actualBoundingBoxAscent - medida.actualBoundingBoxDescent) / 2)
      })
      ctx.globalAlpha = 1
    }

    let quadro = 0
    let ativo = true
    const inicio = performance.now() + atrasoMs
    const passo = (agora: number) => {
      const t = Math.min(1, Math.max(0, (agora - inicio) / duracaoMs))
      desenhar(t)
      if (t < 1) {
        quadro = requestAnimationFrame(passo)
      }
    }
    if (animar) {
      quadro = requestAnimationFrame(passo)
    } else {
      desenhar(1)
      // A fonte pode chegar depois do primeiro desenho.
      void document.fonts?.load(`700 20px ${fonte}`).then(() => ativo && desenhar(1))
    }
    return () => {
      ativo = false
      cancelAnimationFrame(quadro)
    }
  }, [lados, valor, cor, tamanho, animar, atrasoMs, duracaoMs])

  return (
    <canvas
      ref={tela}
      className="dado"
      data-descartado={descartado || undefined}
      style={{ width: tamanho, height: tamanho }}
      aria-hidden="true"
    />
  )
}
