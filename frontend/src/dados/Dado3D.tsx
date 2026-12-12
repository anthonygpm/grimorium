import { useEffect, useRef } from 'react'

import { carregarMotor3D } from './carregarMotor3D.ts'
import type { Dado3D as DadoMontado } from './motor3d.ts'
import { pinturaDe, type EstiloVisual } from './estilos.ts'

interface Props {
  lados: number
  valor: number
  estilo: EstiloVisual
  /** Crítico: o dado mantém o estilo e ganha um brilho dourado (acerto) ou vermelho (falha). */
  destaque?: 'acerto' | 'falha'
  tamanho: number
  animar: boolean
  atrasoMs?: number
  duracaoMs: number
  descartado?: boolean
}

/** Um dado em 3D (three.js) que gira e para com o resultado de frente. Mesmo jeito de usar do 2D. */
export function Dado3D({ lados, valor, estilo, destaque, tamanho, animar, atrasoMs = 0, duracaoMs, descartado }: Props) {
  const tela = useRef<HTMLCanvasElement>(null)

  useEffect(() => {
    const canvas = tela.current
    const ctx = canvas?.getContext('2d')
    if (!canvas || !ctx) {
      return
    }
    let vivo = true
    let quadro = 0
    let dado: DadoMontado | null = null
    const pixels = Math.round(tamanho * Math.min(2, window.devicePixelRatio || 1))
    canvas.width = pixels
    canvas.height = pixels

    const css = getComputedStyle(canvas)
    const token = (nome: string) => css.getPropertyValue(`--color-${nome}`).trim()
    const pintura = pinturaDe(estilo, token)
    const fonte = css.getPropertyValue(pintura.fonte === 'titulo' ? '--font-display' : '--font-body').trim() || 'serif'
    let inicio = performance.now() + atrasoMs
    const fonteCarregada = document.fonts?.load(`600 48px ${fonte}`).catch(() => undefined) ?? Promise.resolve()

    void Promise.all([carregarMotor3D(), fonteCarregada]).then(async ([{ montarDado, montarDadoModelado }]) => {
      if (!vivo) {
        return
      }
      const opcoes = { lados, valor, pintura, fonte, pixels }
      // Modelo do Blender; se não carregar (offline, arquivo ausente), o sólido desenhado aqui.
      const montado = await montarDadoModelado(estilo, opcoes).catch(() => montarDado(opcoes))
      if (!vivo) {
        montado.descartar()
        return
      }
      dado = montado
      // O giro começa quando o modelo chega, para não pular a animação.
      inicio = Math.max(inicio, performance.now())
      const desenhar = (progresso: number) => {
        const imagem = montado.quadro(progresso)
        ctx.clearRect(0, 0, pixels, pixels)
        ctx.drawImage(imagem, 0, 0)
      }
      if (!animar) {
        desenhar(1)
        return
      }
      const passo = (agora: number) => {
        if (!vivo) {
          return
        }
        const k = (agora - inicio) / duracaoMs
        desenhar(k)
        if (k < 1) {
          quadro = requestAnimationFrame(passo)
        }
      }
      quadro = requestAnimationFrame(passo)
    })

    return () => {
      vivo = false
      cancelAnimationFrame(quadro)
      dado?.descartar()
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
