export type StatusConexao = 'desconectado' | 'conectando' | 'conectado' | 'reconectando'

export interface EventoDaMesa<T = unknown> {
  tipo: string
  mesaId: string
  ocorridoEm: string
  dados: T
}

interface Assinatura {
  id: string
  destino: string
  callback: (evento: EventoDaMesa) => void
}

interface QuadroStomp {
  comando: string
  cabecalhos: Record<string, string>
  corpo: string
}

const ATRASO_INICIAL_MS = 1000
const ATRASO_MAXIMO_MS = 15000
const HEARTBEAT_PADRAO_MS = 10000

function montarQuadro(comando: string, cabecalhos: Record<string, string>, corpo = ''): string {
  const linhas = [comando]
  for (const [chave, valor] of Object.entries(cabecalhos)) {
    linhas.push(`${chave}:${valor}`)
  }
  return `${linhas.join('\n')}\n\n${corpo}\0`
}

function interpretarQuadro(bruto: string): QuadroStomp | null {
  const semQuebraInicial = bruto.replace(/^(?:\r?\n)+/, '')
  if (!semQuebraInicial) {
    return null
  }
  const separador = semQuebraInicial.search(/\r?\n\r?\n/)
  const blocoCabecalhos = separador === -1 ? semQuebraInicial : semQuebraInicial.slice(0, separador)
  const corpo =
    separador === -1
      ? ''
      : semQuebraInicial.slice(separador).replace(/^\r?\n\r?\n/, '')

  const linhas = blocoCabecalhos.split(/\r?\n/)
  const comando = linhas[0]?.trim()
  if (!comando) {
    return null
  }

  const cabecalhos: Record<string, string> = {}
  for (const linha of linhas.slice(1)) {
    const doisPontos = linha.indexOf(':')
    if (doisPontos > 0) {
      cabecalhos[linha.slice(0, doisPontos)] = linha.slice(doisPontos + 1)
    }
  }
  return { comando, cabecalhos, corpo }
}

function urlWebSocketPadrao(): string {
  const protocolo = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocolo}//${window.location.host}/ws`
}

/**
 * Cliente STOMP 1.2 sobre WebSocket nativo, com heartbeat e reconexão automática
 * (backoff exponencial + retomada imediata ao recuperar conexão de rede).
 */
export class ClienteStomp {
  private readonly url: string
  private ws: WebSocket | null = null
  private status: StatusConexao = 'desconectado'
  private encerradoManualmente = false
  private conectado = false
  private tentativasReconexao = 0
  private timerReconexao: number | null = null
  private timerHeartbeat: number | null = null
  private buffer = ''
  private proximoIdAssinatura = 1
  private readonly assinaturas = new Map<string, Assinatura>()
  private readonly ouvintesStatus = new Set<(status: StatusConexao) => void>()

  constructor(url: string = urlWebSocketPadrao()) {
    this.url = url
  }

  conectar(): void {
    this.encerradoManualmente = false
    window.addEventListener('online', this.aoVoltarOnline)
    this.abrirSocket(false)
  }

  desconectar(): void {
    this.encerradoManualmente = true
    window.removeEventListener('online', this.aoVoltarOnline)
    this.limparTimers()
    this.conectado = false
    if (this.ws) {
      const socket = this.ws
      this.ws = null
      if (socket.readyState === WebSocket.OPEN) {
        socket.send(montarQuadro('DISCONNECT', {}))
      }
      socket.close()
    }
    this.atualizarStatus('desconectado')
  }

  assinar(destino: string, callback: (evento: EventoDaMesa) => void): () => void {
    const id = `sub-${this.proximoIdAssinatura++}`
    const assinatura: Assinatura = { id, destino, callback }
    this.assinaturas.set(id, assinatura)

    if (this.conectado && this.ws?.readyState === WebSocket.OPEN) {
      this.enviarSubscribe(assinatura)
    }

    return () => {
      this.assinaturas.delete(id)
      if (this.conectado && this.ws?.readyState === WebSocket.OPEN) {
        this.ws.send(montarQuadro('UNSUBSCRIBE', { id }))
      }
    }
  }

  aoMudarStatus(ouvinte: (status: StatusConexao) => void): () => void {
    this.ouvintesStatus.add(ouvinte)
    ouvinte(this.status)
    return () => {
      this.ouvintesStatus.delete(ouvinte)
    }
  }

  private readonly aoVoltarOnline = (): void => {
    if (this.encerradoManualmente || this.conectado) {
      return
    }
    if (this.timerReconexao !== null) {
      window.clearTimeout(this.timerReconexao)
      this.timerReconexao = null
    }
    this.tentativasReconexao = 0
    this.abrirSocket(true)
  }

  private abrirSocket(reconectando: boolean): void {
    if (this.encerradoManualmente) {
      return
    }
    if (this.ws && (this.ws.readyState === WebSocket.OPEN || this.ws.readyState === WebSocket.CONNECTING)) {
      return
    }

    this.atualizarStatus(reconectando ? 'reconectando' : 'conectando')
    this.buffer = ''

    const ws = new WebSocket(this.url)
    this.ws = ws

    ws.onopen = () => {
      if (this.ws !== ws) {
        return
      }
      ws.send(
        montarQuadro('CONNECT', {
          'accept-version': '1.2',
          'heart-beat': `${HEARTBEAT_PADRAO_MS},${HEARTBEAT_PADRAO_MS}`,
        }),
      )
    }

    ws.onmessage = (evento) => {
      if (this.ws !== ws || typeof evento.data !== 'string') {
        return
      }
      this.processarDados(evento.data)
    }

    ws.onclose = () => {
      if (this.ws !== ws) {
        return
      }
      this.ws = null
      this.conectado = false
      this.pararHeartbeat()
      if (!this.encerradoManualmente) {
        this.agendarReconexao()
      }
    }
  }

  private processarDados(dados: string): void {
    this.buffer += dados
    const partes = this.buffer.split('\0')
    this.buffer = partes.pop() ?? ''

    for (const parte of partes) {
      const quadro = interpretarQuadro(parte)
      if (quadro) {
        this.tratarQuadro(quadro)
      }
    }

    // Descarta acumulação de heartbeats puros ("\n") quando não há quadro parcial.
    if (/^(?:\r?\n)+$/.test(this.buffer)) {
      this.buffer = ''
    }
  }

  private tratarQuadro(quadro: QuadroStomp): void {
    if (quadro.comando === 'CONNECTED') {
      this.conectado = true
      this.tentativasReconexao = 0
      this.atualizarStatus('conectado')
      this.iniciarHeartbeat(quadro.cabecalhos['heart-beat'])
      for (const assinatura of this.assinaturas.values()) {
        this.enviarSubscribe(assinatura)
      }
      return
    }

    if (quadro.comando === 'MESSAGE') {
      const id = quadro.cabecalhos['subscription']
      const assinatura = id ? this.assinaturas.get(id) : undefined
      if (!assinatura) {
        return
      }
      try {
        const evento = JSON.parse(quadro.corpo) as EventoDaMesa
        assinatura.callback(evento)
      } catch {
        // Ignora mensagens malformadas sem derrubar a conexão.
      }
    }
  }

  private enviarSubscribe(assinatura: Assinatura): void {
    this.ws?.send(
      montarQuadro('SUBSCRIBE', {
        id: assinatura.id,
        destination: assinatura.destino,
      }),
    )
  }

  private iniciarHeartbeat(cabecalho?: string): void {
    this.pararHeartbeat()
    const servidorEsperaMs = Number(cabecalho?.split(',')[1] ?? 0)
    const intervalo =
      Number.isFinite(servidorEsperaMs) && servidorEsperaMs > 0
        ? Math.max(1000, Math.min(HEARTBEAT_PADRAO_MS, servidorEsperaMs))
        : HEARTBEAT_PADRAO_MS

    this.timerHeartbeat = window.setInterval(() => {
      if (this.ws?.readyState === WebSocket.OPEN && this.conectado) {
        this.ws.send('\n')
      }
    }, intervalo)
  }

  private agendarReconexao(): void {
    if (this.timerReconexao !== null) {
      return
    }
    this.atualizarStatus('reconectando')
    const atraso = Math.min(ATRASO_MAXIMO_MS, ATRASO_INICIAL_MS * 2 ** this.tentativasReconexao)
    this.tentativasReconexao += 1
    this.timerReconexao = window.setTimeout(() => {
      this.timerReconexao = null
      this.abrirSocket(true)
    }, atraso)
  }

  private pararHeartbeat(): void {
    if (this.timerHeartbeat !== null) {
      window.clearInterval(this.timerHeartbeat)
      this.timerHeartbeat = null
    }
  }

  private limparTimers(): void {
    this.pararHeartbeat()
    if (this.timerReconexao !== null) {
      window.clearTimeout(this.timerReconexao)
      this.timerReconexao = null
    }
  }

  private atualizarStatus(novo: StatusConexao): void {
    if (this.status === novo) {
      return
    }
    this.status = novo
    for (const ouvinte of this.ouvintesStatus) {
      ouvinte(novo)
    }
  }
}
