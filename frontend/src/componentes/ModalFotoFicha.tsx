import { Alert, Button, FileButton, Group, Modal, Slider, Stack, Text } from '@mantine/core'
import { useEffect, useRef, useState, type PointerEvent } from 'react'

import { api, ErroApi, type Ficha } from '../api.ts'

interface Props {
  mesaId: string
  ficha: Ficha
  aoFechar: () => void
  aoSalvar: () => void
}

const LADO_SAIDA = 256
const LADO_VISOR = 240

/**
 * Foto do personagem: escolhe uma imagem, arrasta e aproxima para recortar um quadrado.
 * O recorte vira um WebP de 256x256 (uns 20–40 KB) antes de ir para o servidor.
 */
export function ModalFotoFicha({ mesaId, ficha, aoFechar, aoSalvar }: Props) {
  const [imagem, setImagem] = useState<HTMLImageElement | null>(null)
  const [zoom, setZoom] = useState(1)
  const [deslocamento, setDeslocamento] = useState({ x: 0, y: 0 })
  const [salvando, setSalvando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const arrasto = useRef<{ x: number; y: number; inicio: { x: number; y: number } } | null>(null)
  const visor = useRef<HTMLCanvasElement>(null)

  // Escala em que a imagem cobre o visor inteiro com zoom 1.
  const base = imagem ? LADO_VISOR / Math.min(imagem.naturalWidth, imagem.naturalHeight) : 1

  function limitar(x: number, y: number, z = zoom) {
    if (!imagem) {
      return { x, y }
    }
    const folgaX = Math.max(0, (imagem.naturalWidth * base * z - LADO_VISOR) / 2)
    const folgaY = Math.max(0, (imagem.naturalHeight * base * z - LADO_VISOR) / 2)
    return { x: Math.min(folgaX, Math.max(-folgaX, x)), y: Math.min(folgaY, Math.max(-folgaY, y)) }
  }

  // Desenha o recorte num canvas: o mesmo desenho serve para a prévia e para a saída.
  function desenhar(canvas: HTMLCanvasElement, lado: number) {
    const ctx = canvas.getContext('2d')
    if (!ctx || !imagem) {
      return
    }
    canvas.width = lado
    canvas.height = lado
    const escala = (base * zoom * lado) / LADO_VISOR
    const w = imagem.naturalWidth * escala
    const h = imagem.naturalHeight * escala
    const fator = lado / LADO_VISOR
    ctx.imageSmoothingQuality = 'high'
    ctx.drawImage(imagem, (lado - w) / 2 + deslocamento.x * fator, (lado - h) / 2 + deslocamento.y * fator, w, h)
  }

  useEffect(() => {
    if (visor.current && imagem) {
      desenhar(visor.current, LADO_VISOR * Math.min(2, window.devicePixelRatio || 1))
    }
  })

  function escolher(arquivo: File | null) {
    setErro(null)
    if (!arquivo) {
      return
    }
    if (!arquivo.type.startsWith('image/')) {
      setErro('Escolha um arquivo de imagem.')
      return
    }
    const url = URL.createObjectURL(arquivo)
    const nova = new Image()
    nova.onload = () => {
      setImagem(nova)
      setZoom(1)
      setDeslocamento({ x: 0, y: 0 })
    }
    nova.onerror = () => setErro('Não foi possível abrir esta imagem.')
    nova.src = url
  }

  function aoPressionar(e: PointerEvent<HTMLCanvasElement>) {
    e.currentTarget.setPointerCapture(e.pointerId)
    arrasto.current = { x: e.clientX, y: e.clientY, inicio: deslocamento }
  }

  function aoMover(e: PointerEvent<HTMLCanvasElement>) {
    if (!arrasto.current) {
      return
    }
    const { x, y, inicio } = arrasto.current
    setDeslocamento(limitar(inicio.x + e.clientX - x, inicio.y + e.clientY - y))
  }

  async function salvar() {
    if (!imagem) {
      return
    }
    setSalvando(true)
    setErro(null)
    try {
      const saida = document.createElement('canvas')
      desenhar(saida, LADO_SAIDA)
      const blob = await new Promise<Blob | null>((resolver) => saida.toBlob(resolver, 'image/webp', 0.86))
      if (!blob) {
        throw new Error('sem blob')
      }
      // Navegadores sem WebP devolvem PNG; o servidor aceita os dois.
      await api.definirFotoFicha(mesaId, ficha.id, blob)
      aoSalvar()
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível salvar a foto.')
      setSalvando(false)
    }
  }

  async function remover() {
    setSalvando(true)
    setErro(null)
    try {
      await api.removerFotoFicha(mesaId, ficha.id)
      aoSalvar()
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível remover a foto.')
      setSalvando(false)
    }
  }

  return (
    <Modal opened onClose={aoFechar} title={`Foto de ${ficha.nome}`} centered>
      <Stack gap="sm" align="center">
        {imagem ? (
          <>
            <canvas
              ref={visor}
              className="recorte-foto"
              style={{ width: LADO_VISOR, height: LADO_VISOR }}
              onPointerDown={aoPressionar}
              onPointerMove={aoMover}
              onPointerUp={() => (arrasto.current = null)}
              onPointerCancel={() => (arrasto.current = null)}
              aria-label="Arraste para posicionar a foto"
            />
            <Slider
              w={LADO_VISOR}
              min={1}
              max={4}
              step={0.01}
              value={zoom}
              onChange={(z) => {
                setZoom(z)
                setDeslocamento((d) => limitar(d.x, d.y, z))
              }}
              label={null}
              aria-label="Aproximar"
            />
            <Text size="xs" c="dimmed">
              Arraste para posicionar; use a barra para aproximar.
            </Text>
          </>
        ) : (
          <Text size="sm" c="dimmed" ta="center">
            Escolha uma imagem do personagem. Você ajusta o recorte quadrado antes de salvar.
          </Text>
        )}

        {erro && <Alert color="vermelhao" w="100%">{erro}</Alert>}

        <Group justify="space-between" w="100%">
          <Group gap="xs">
            <FileButton onChange={escolher} accept="image/png,image/jpeg,image/webp">
              {(props) => (
                <Button variant="default" {...props}>
                  {imagem ? 'Outra imagem' : 'Escolher imagem'}
                </Button>
              )}
            </FileButton>
            {ficha.fotoVersao && !imagem && (
              <Button variant="subtle" color="vermelhao" onClick={remover} loading={salvando}>
                Remover foto
              </Button>
            )}
          </Group>
          <Button onClick={salvar} disabled={!imagem} loading={salvando && !!imagem}>
            Salvar
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}
