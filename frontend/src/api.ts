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
}

/** Endereço que inicia o login com Discord (redireciona para o Discord). */
export const URL_LOGIN_DISCORD = '/oauth2/authorization/discord'
