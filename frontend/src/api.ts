// Cliente da API. Os tipos ainda são escritos à mão; a geração a partir do
// contrato OpenAPI (/api/docs) entra quando houver mais endpoints.

export interface StatusResponse {
  aplicacao: string
  bancoDisponivel: boolean
  horario: string
}

export interface Usuario {
  id: string
  nomeExibicao: string
  email: string | null
}

export interface Provedores {
  senha: boolean
  discord: boolean
}

export interface CadastroPedido {
  nomeExibicao: string
  email: string
  senha: string
}

export interface LoginPedido {
  email: string
  senha: string
}

export type Papel = 'MESTRE' | 'JOGADOR'

export interface MesaResumo {
  id: string
  nome: string
  sistema: string
  papel: Papel
  criadoEm: string
}

export interface Participante {
  usuarioId: string
  nomeExibicao: string
  papel: Papel
  entrouEm: string
}

export interface MesaDetalhe {
  id: string
  nome: string
  sistema: string
  meuPapel: Papel
  criadoEm: string
  participantes: Participante[]
}

export interface CriarMesaPedido {
  nome: string
  sistema: string
}

export interface ConviteInfo {
  ativo: boolean
  token: string | null
  criadoEm: string | null
}

export interface ConvitePublico {
  mesaNome: string
  sistema: string
}

export interface RecursoEstado {
  chave: string
  gasto: number
  disponivel: number
  maximo: number
}

export interface EstadoFicha {
  fichaId: string
  mesaId: string
  donoId: string | null
  nomePersonagem: string
  pvAtual: number
  pvMaximo: number
  pvTemporario: number
  recursos: RecursoEstado[]
  atualizadoEm: string
}

export interface CriarEstadoFichaPedido {
  nomePersonagem: string
  donoId?: string | null
}

export interface Combatente {
  id: string
  fichaId: string | null
  nome: string
  npc: boolean
  iniciativa: number
  bonusIniciativa: number
  ordem: number
  turnoAtual: boolean
}

export interface Encontro {
  id: string
  mesaId: string
  nome: string
  rodada: number
  indiceTurno: number
  combatenteAtualId: string | null
  criadoEm: string
  combatentes: Combatente[]
}

export interface EncontroEstado {
  ativo: boolean
  encontro: Encontro | null
}

export interface IniciarEncontroPedido {
  nome?: string
}

export interface AdicionarCombatentePedido {
  fichaId?: string | null
  nome?: string
  npc?: boolean
  rolarIniciativa?: boolean
  iniciativa?: number | null
  bonusIniciativa?: number | null
  manterOrdemManual?: boolean
}

const SISTEMAS_CONHECIDOS: Record<string, string> = {
  dnd5e: 'D&D 5e',
  'ordem-paranormal': 'Ordem Paranormal',
}

export function rotuloSistema(slug: string): string {
  return SISTEMAS_CONHECIDOS[slug] ?? slug
}

/** Erro da API no formato ProblemDetail, com a mensagem pronta para mostrar. */
export class ErroApi extends Error {
  readonly status: number
  readonly campos: Record<string, string>

  constructor(status: number, mensagem: string, campos: Record<string, string> = {}) {
    super(mensagem)
    this.status = status
    this.campos = campos
  }
}

async function requisitar<T>(caminho: string, opcoes: RequestInit = {}): Promise<T> {
  const resposta = await fetch(caminho, {
    ...opcoes,
    headers: { 'Content-Type': 'application/json', ...opcoes.headers },
  })

  if (!resposta.ok) {
    const corpo = await resposta.json().catch(() => ({}))
    throw new ErroApi(resposta.status, corpo.detail ?? `Erro ${resposta.status}`, corpo.campos ?? {})
  }

  if (resposta.status === 204) {
    return undefined as T
  }
  return resposta.json()
}

export const api = {
  status: () => requisitar<StatusResponse>('/api/status'),
  provedores: () => requisitar<Provedores>('/api/auth/provedores'),
  eu: () => requisitar<Usuario>('/api/auth/eu'),
  cadastrar: (pedido: CadastroPedido) =>
    requisitar<Usuario>('/api/auth/cadastro', { method: 'POST', body: JSON.stringify(pedido) }),
  entrar: (pedido: LoginPedido) =>
    requisitar<Usuario>('/api/auth/login', { method: 'POST', body: JSON.stringify(pedido) }),
  sair: () => requisitar<void>('/api/auth/logout', { method: 'POST' }),
  mesas: () => requisitar<MesaResumo[]>('/api/mesas'),
  mesa: (id: string) => requisitar<MesaDetalhe>(`/api/mesas/${id}`),
  criarMesa: (pedido: CriarMesaPedido) =>
    requisitar<MesaDetalhe>('/api/mesas', { method: 'POST', body: JSON.stringify(pedido) }),
  removerParticipante: (mesaId: string, usuarioId: string) =>
    requisitar<void>(`/api/mesas/${mesaId}/participantes/${usuarioId}`, { method: 'DELETE' }),
  conviteDaMesa: (mesaId: string) => requisitar<ConviteInfo>(`/api/mesas/${mesaId}/convite`),
  gerarConvite: (mesaId: string) => requisitar<ConviteInfo>(`/api/mesas/${mesaId}/convite`, { method: 'POST' }),
  revogarConvite: (mesaId: string) => requisitar<void>(`/api/mesas/${mesaId}/convite`, { method: 'DELETE' }),
  verConvitePublico: (token: string) =>
    requisitar<ConvitePublico>(`/api/convites/${encodeURIComponent(token)}`),
  entrarPorConvite: (token: string) =>
    requisitar<MesaDetalhe>(`/api/convites/${encodeURIComponent(token)}/entrar`, { method: 'POST' }),
  estadosDaMesa: (mesaId: string) => requisitar<EstadoFicha[]>(`/api/mesas/${mesaId}/estados`),
  criarEstadoFicha: (mesaId: string, pedido: CriarEstadoFichaPedido) =>
    requisitar<EstadoFicha>(`/api/mesas/${mesaId}/estados`, {
      method: 'POST',
      body: JSON.stringify(pedido),
    }),
  aplicarDano: (mesaId: string, fichaId: string, valor: number) =>
    requisitar<EstadoFicha>(`/api/mesas/${mesaId}/estados/${fichaId}/dano`, {
      method: 'POST',
      body: JSON.stringify({ valor }),
    }),
  aplicarCura: (mesaId: string, fichaId: string, valor: number) =>
    requisitar<EstadoFicha>(`/api/mesas/${mesaId}/estados/${fichaId}/cura`, {
      method: 'POST',
      body: JSON.stringify({ valor }),
    }),
  definirPvTemporario: (mesaId: string, fichaId: string, valor: number) =>
    requisitar<EstadoFicha>(`/api/mesas/${mesaId}/estados/${fichaId}/pv-temporario`, {
      method: 'PUT',
      body: JSON.stringify({ valor }),
    }),
  alterarRecurso: (mesaId: string, fichaId: string, chave: string, gasto: number) =>
    requisitar<EstadoFicha>(`/api/mesas/${mesaId}/estados/${fichaId}/recursos/${encodeURIComponent(chave)}`, {
      method: 'PUT',
      body: JSON.stringify({ gasto }),
    }),
  encontroDaMesa: (mesaId: string) => requisitar<EncontroEstado>(`/api/mesas/${mesaId}/encontro`),
  iniciarEncontro: (mesaId: string, pedido: IniciarEncontroPedido = {}) =>
    requisitar<EncontroEstado>(`/api/mesas/${mesaId}/encontro`, {
      method: 'POST',
      body: JSON.stringify(pedido),
    }),
  adicionarCombatente: (mesaId: string, pedido: AdicionarCombatentePedido) =>
    requisitar<EncontroEstado>(`/api/mesas/${mesaId}/encontro/combatentes`, {
      method: 'POST',
      body: JSON.stringify(pedido),
    }),
  removerCombatente: (mesaId: string, combatenteId: string) =>
    requisitar<EncontroEstado>(`/api/mesas/${mesaId}/encontro/combatentes/${combatenteId}`, {
      method: 'DELETE',
    }),
  reordenarEncontro: (mesaId: string, combatenteIds: string[]) =>
    requisitar<EncontroEstado>(`/api/mesas/${mesaId}/encontro/ordem`, {
      method: 'PUT',
      body: JSON.stringify({ combatenteIds }),
    }),
  ordenarEncontroPorIniciativa: (mesaId: string) =>
    requisitar<EncontroEstado>(`/api/mesas/${mesaId}/encontro/ordenar-por-iniciativa`, {
      method: 'POST',
    }),
  avancarTurno: (mesaId: string) =>
    requisitar<EncontroEstado>(`/api/mesas/${mesaId}/encontro/proximo-turno`, {
      method: 'POST',
    }),
  voltarTurno: (mesaId: string) =>
    requisitar<EncontroEstado>(`/api/mesas/${mesaId}/encontro/turno-anterior`, {
      method: 'POST',
    }),
  encerrarEncontro: (mesaId: string) =>
    requisitar<EncontroEstado>(`/api/mesas/${mesaId}/encontro`, {
      method: 'DELETE',
    }),
}

/** Endereço que inicia o login com Discord (redireciona para o Discord). */
export const URL_LOGIN_DISCORD = '/oauth2/authorization/discord'
