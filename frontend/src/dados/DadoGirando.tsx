import { useEffect, useRef } from 'react'

import { pinturaDe, sementeira, type EstiloVisual } from './estilos.ts'
import { aplicar, deFrente, facesDoDado, formatoDoDado, girar, multiplicar, vetorial, type Vetor } from './poliedro.ts'

interface Props {
  lados: number
  valor: number
  estilo: EstiloVisual
  /** Crítico no d20: o dado mantém o estilo e ganha um brilho dourado (acerto) ou vermelho (falha). */
  destaque?: 'acerto' | 'falha'
  tamanho: number
  animar: boolean
  atrasoMs?: number
  duracaoMs: number
  descartado?: boolean
}

const suavizar = (t: number) => 1 - (1 - t) ** 3
const LUZ: Vetor = [-0.42, 0.62, 0.66]

/** Um dado em 3D de verdade (sem biblioteca), que gira e para com o resultado de frente. */
export function DadoGirando({
  lados,
  valor,
  estilo,
  destaque,
  tamanho,
  animar,
  atrasoMs = 0,
  duracaoMs,
  descartado,
}: Props) {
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

    const estiloCss = getComputedStyle(canvas)
    const token = (nome: string) => estiloCss.getPropertyValue(`--color-${nome}`).trim()
    const pintura = pinturaDe(estilo, token)
    const sombra = token('sombra')
    const luz = token('luz')
    const fonte = estiloCss.getPropertyValue(pintura.fonte === 'titulo' ? '--font-display' : '--font-body')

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

      // Degradê do corpo (metal, galáxia) atravessa o dado inteiro, da luz para a sombra.
      const corpo = Array.isArray(pintura.corpo)
        ? (() => {
            const g = ctx.createLinearGradient(cx - r, cy - r, cx + r, cy + r)
            g.addColorStop(0, pintura.corpo[0])
            g.addColorStop(1, pintura.corpo[1])
            return g
          })()
        : pintura.corpo

      faces.forEach((face, indice) => {
        const normal = aplicar(giro, face.normal)
        if (normal[2] <= 0.02) {
          return
        }
        const contorno = new Path2D()
        face.vertices.forEach((v, i) => {
          const [x, y] = aplicar(giro, v)
          if (i === 0) {
            contorno.moveTo(cx + x * r, cy - y * r)
          } else {
            contorno.lineTo(cx + x * r, cy - y * r)
          }
        })
        contorno.closePath()

        ctx.setTransform(densidade, 0, 0, densidade, 0, 0)
        ctx.globalAlpha = 1
        ctx.fillStyle = corpo
        ctx.fill(contorno)
        const brilho = normal[0] * LUZ[0] + normal[1] * LUZ[1] + normal[2] * LUZ[2]
        ctx.globalAlpha = (brilho > 0.72 ? (brilho - 0.72) * 0.6 : (0.72 - brilho) * 0.62) * pintura.relevo
        ctx.fillStyle = brilho > 0.72 ? luz : sombra
        ctx.fill(contorno)

        // A partir daqui, desenha no plano da face (o disco e o número se inclinam com ela).
        const centro = aplicar(giro, face.centro)
        const cima = aplicar(giro, face.cima)
        const direita = aplicar(giro, vetorial(face.cima, face.normal))
        const noPlanoDaFace = () =>
          ctx.setTransform(
            direita[0] * densidade,
            -direita[1] * densidade,
            -cima[0] * densidade,
            cima[1] * densidade,
            (cx + centro[0] * r) * densidade,
            (cy - centro[1] * r) * densidade,
          )
        const folga = face.folga * r

        if (pintura.brilho || pintura.respingo) {
          ctx.save()
          ctx.clip(contorno)
          noPlanoDaFace()
          const sorte = sementeira(indice + 1 + lados * 31)
          if (pintura.brilho) {
            ctx.fillStyle = pintura.brilho
            for (let i = 0; i < 14; i++) {
              ctx.globalAlpha = 0.25 + sorte() * 0.6
              const raioPonto = Math.max(0.4, tamanho / 260) * (0.5 + sorte())
              ctx.beginPath()
              ctx.arc((sorte() - 0.5) * folga * 2.6, (sorte() - 0.5) * folga * 2.6, raioPonto, 0, Math.PI * 2)
              ctx.fill()
            }
          }
          if (pintura.respingo) {
            ctx.fillStyle = pintura.respingo
            for (let i = 0; i < 5; i++) {
              const x = (sorte() - 0.5) * folga * 2.4
              const y = (sorte() - 0.5) * folga * 2.4
              const raioMancha = folga * (0.05 + sorte() * 0.12)
              ctx.globalAlpha = 0.85
              ctx.beginPath()
              ctx.ellipse(x, y, raioMancha, raioMancha * (0.6 + sorte() * 0.5), sorte() * Math.PI, 0, Math.PI * 2)
              ctx.fill()
              // Gotas menores em volta da mancha.
              for (let j = 0; j < 3; j++) {
                ctx.beginPath()
                ctx.arc(x + (sorte() - 0.5) * raioMancha * 4, y + (sorte() - 0.5) * raioMancha * 4,
                  raioMancha * 0.22, 0, Math.PI * 2)
                ctx.fill()
              }
            }
          }
          ctx.restore()
        }

        ctx.setTransform(densidade, 0, 0, densidade, 0, 0)
        ctx.globalAlpha = 1
        ctx.strokeStyle = pintura.aresta
        ctx.lineWidth = Math.max(1, tamanho * pintura.espessuraAresta)
        ctx.stroke(contorno)

        const texto = String(indice === 0 ? valor : ((valor + indice * 7) % formato) + 1)
        noPlanoDaFace()
        const daFrente = indice === 0
        if (pintura.disco) {
          ctx.globalAlpha = daFrente ? 1 : 0.7
          ctx.fillStyle = pintura.disco
          ctx.beginPath()
          ctx.arc(0, 0, folga * 0.74, 0, Math.PI * 2)
          ctx.fill()
          if (pintura.anel) {
            ctx.strokeStyle = pintura.anel
            ctx.lineWidth = Math.max(0.8, tamanho / 180)
            ctx.setLineDash([folga * 0.09, folga * 0.07])
            ctx.beginPath()
            ctx.arc(0, 0, folga * 0.9, 0, Math.PI * 2)
            ctx.stroke()
            ctx.setLineDash([])
          }
        }
        const corpoDoTexto = pintura.disco
          ? folga * (texto.length > 1 ? 0.92 : 1.12)
          : folga * (texto.length > 2 ? 0.9 : 1.34)
        ctx.globalAlpha = daFrente ? 1 : 0.38
        ctx.font = `700 ${corpoDoTexto}px ${fonte}`
        ctx.textAlign = 'center'
        ctx.textBaseline = 'alphabetic'
        const medida = ctx.measureText(texto)
        const base = (medida.actualBoundingBoxAscent - medida.actualBoundingBoxDescent) / 2
        if (pintura.contornoNumero) {
          ctx.strokeStyle = pintura.contornoNumero
          ctx.lineWidth = Math.max(1, corpoDoTexto / 9)
          ctx.strokeText(texto, 0, base)
        }
        ctx.fillStyle = pintura.numero
        ctx.fillText(texto, 0, base)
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
  }, [lados, valor, estilo, tamanho, animar, atrasoMs, duracaoMs])

  return (
    <canvas
      ref={tela}
      className="dado"
      data-descartado={descartado || undefined}
      data-destaque={destaque}
      style={{ width: tamanho, height: tamanho }}
      aria-hidden="true"
    />
  )
}
