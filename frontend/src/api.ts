// Cliente da API. Os tipos ainda são escritos à mão; a geração a partir do
// contrato OpenAPI (/api/docs) entra quando houver mais endpoints.

export interface StatusResponse {
  aplicacao: string
  bancoDisponivel: boolean
  horario: string
}

/** Estilos de dado que cada pessoa escolhe (o dado de pavor tem visual próprio, fora da lista). */
export type EstiloDeDado =
  | 'nanquim'
  | 'classico'
  | 'galaxia'
  | 'ornamentado-amarelo'
  | 'ornamentado-vermelho'
  | 'ornamentado-azul'
  | 'ornamentado-verde'
  | 'entalhe'

export interface Usuario {
  id: string
  nomeExibicao: string
  email: string | null
  estiloDados: EstiloDeDado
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
  fotoVersao?: number | null
  /** Faces do dado de pavor que rola junto nos testes; nulo = sem pavor. */
  dadoDePavor?: number | null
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

export type ModoRolagem = 'NORMAL' | 'VANTAGEM' | 'DESVANTAGEM'
export type OrigemRolagem = 'SITE' | 'TTS'

export interface GrupoDadosRolados {
  lados: number
  sinal: number
  valores: number[]
  escolhidos: number[]
  /** Dado de pavor: não soma (sinal 0) e anula os menores; abraçado, soma como dado bônus (sinal 1). */
  pavor?: boolean
}

export interface Rolagem {
  id: string
  mesaId: string
  autorId: string
  autorNome: string
  /** Estilo dos dados de quem rolou. */
  autorEstiloDados?: EstiloDeDado
  fichaId: string | null
  chaveCampo: string | null
  rotulo: string | null
  expressao: string
  modo: ModoRolagem
  origem: OrigemRolagem
  dadosRolados: GrupoDadosRolados[]
  modificador: number
  total: number
  secreta: boolean
  momentoEspecial: boolean
  criadoEm: string
  /** Crítico pela regra do sistema (só em testes). */
  critico?: 'SUCESSO' | 'FALHA' | null
  /** Passos que o dado de pavor desceu neste teste (Controlar o Pavor). */
  pavorPassos?: number
  /** O dado de pavor virou dado bônus (Abraçar o Pavor). */
  pavorAbracado?: boolean
  /** Saiu 1 no dado de pavor: o medo passou. */
  pavorVencido?: boolean
}

/** Controlar (passos, custa recurso por passo) ou abraçar (dado bônus) o pavor, só neste teste. */
export interface ControlePavor {
  controlarPavor?: number
  abracarPavor?: boolean
}

export interface RolarExpressaoPedido {
  expressao: string
  modo?: ModoRolagem
  rotulo?: string | null
  secreta?: boolean
}

export interface RolarCampoPedido extends ControlePavor {
  fichaId: string
  chave: string
  modo?: ModoRolagem
  bonusExtra?: number | null
  rotulo?: string | null
  secreta?: boolean
}

export interface RegistrarRolagemTtsPedido extends ControlePavor {
  fichaId?: string | null
  chave?: string | null
  expressao?: string | null
  modo?: ModoRolagem
  bonusExtra?: number | null
  valoresDados: number[]
  rotulo?: string | null
  momentoEspecial?: boolean
  secreta?: boolean
}

export interface AtualizarRolagemPedido {
  rotulo?: string | null
  momentoEspecial?: boolean
  valoresDados?: number[]
}

// ---------- Sistemas e fichas ----------

export interface GrupoSistema {
  chave: string
  rotulo: string
}

export interface CampoSistema {
  chave: string
  rotulo: string
  tipo: 'inteiro' | 'booleano'
  padrao: number | boolean | null
  min: number | null
  max: number | null
  grupo: string | null
  /** Como a aba "Da ficha" rola este valor (ex.: 1d{fisico}+1d{luta}); sem ela, 1d20 + valor. */
  rolagem?: string | null
  /** A rolagem é um teste: o dado de pavor, se houver, rola junto. */
  teste?: boolean | null
}

export interface DerivadoSistema {
  chave: string
  rotulo: string
  formula: string
  grupo: string | null
  /** Como a aba "Da ficha" rola este valor (ex.: 1d{fisico}+1d{luta}); sem ela, 1d20 + valor. */
  rolagem?: string | null
  /** A rolagem é um teste: o dado de pavor, se houver, rola junto. */
  teste?: boolean | null
}

export interface RecursoSistema {
  chave: string
  rotulo: string
  maximo: string
}

/** Definição de um sistema de RPG (docs/formato-sistema.md). */
export interface PersonagemPronto {
  chave: string
  nome: string
  descricao?: string | null
  valoresBase: ValoresBase
  /** Data URL da foto. */
  foto?: string | null
}

export interface DadoDePavorSistema {
  /** Faces ao receber o efeito (padrão 6). */
  inicial?: number | null
  /** Recurso gasto para controlar ou abraçar (ex.: "pd"). */
  recurso?: string | null
  /** Custo por passo reduzido (padrão 1). */
  custoControlar?: number | null
  /** Custo para virar dado bônus (padrão 5). */
  custoAbracar?: number | null
}

export interface DefinicaoSistema {
  formato: number
  id: string
  nome: string
  versao: string
  descricao: string | null
  grupos: GrupoSistema[]
  campos: CampoSistema[]
  derivados: DerivadoSistema[]
  recursos: RecursoSistema[]
  /** Dado de pavor (ex.: Ordem Paranormal 2): quem está com ele fica no estado ao vivo. */
  dadoDePavor?: DadoDePavorSistema | null
  /** Críticos dos testes (ex.: dois dados iguais de 6 ou mais). */
  critico?: { iguaisMinimo?: number | null; falhaTodosUm?: boolean | null; descartarMenorCom?: number | null } | null
  /** Personagens prontos (ex.: fichas prontas da aventura). */
  personagens?: PersonagemPronto[] | null
}

export type ValoresBase = Record<string, number | boolean>

export interface Ficha {
  id: string
  mesaId: string
  donoId: string | null
  nome: string
  sistema: string
  valoresBase: ValoresBase
  calculados: Record<string, number>
  atualizadoEm: string
  /** Versão da foto (nula = sem foto, mostra as letras). */
  fotoVersao?: number | null
}

export interface SalvarFichaPedido {
  nome: string
  donoId?: string | null
  valoresBase: ValoresBase
  /** Chave de um personagem pronto: a ficha nasce com a foto dele (só ao criar). */
  personagem?: string | null
}

export type TipoAlteracaoFicha = 'PV' | 'PV_TEMPORARIO' | 'RECURSO' | 'VALOR_BASE' | 'FICHA' | 'PAVOR'

export interface RegistroAlteracaoFicha {
  id: string
  mesaId: string
  fichaId: string
  autorId: string
  autorNome: string
  tipo: TipoAlteracaoFicha
  campo: string
  valorAnterior: string | null
  valorNovo: string | null
  detalhe: string | null
  ocorridoEm: string
}

/** Sistema na lista da página "Sistemas" e na escolha do sistema da mesa. */
export interface SistemaResumo {
  id: string
  nome: string
  versao: string
  descricao: string | null
  /** Veio com o Grimorium (ex.: D&D 5e); ninguém altera pelo site. */
  embutido: boolean
  autorNome: string | null
  /** Quem pediu a lista foi quem importou: só essa pessoa atualiza e arquiva. */
  meu: boolean
  /** Não aparece ao criar mesa; as mesas que já usam continuam normais. */
  arquivado: boolean
}

/** Problema numa definição de sistema, com o caminho no JSON (ex.: derivados[3].formula). */
export interface ErroDeDefinicao {
  caminho: string
  mensagem: string
}

/** Ficha que perde valores com a atualização do sistema (resposta 409 antes de confirmar). */
export interface ImpactoNaFicha {
  fichaId: string
  fichaNome: string
  mesaId: string
  mesaNome: string
  campos: { chave: string; valorAtual: string | null; motivo: string }[]
}

export interface ResultadoAtualizacaoSistema {
  sistema: SistemaResumo
  fichasAjustadas: number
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
  /** Problemas de uma definição de sistema (importar/atualizar), cada um com o caminho. */
  readonly erros: ErroDeDefinicao[]
  /** Fichas afetadas por uma atualização de sistema que ainda precisa de confirmação. */
  readonly impactos: ImpactoNaFicha[]

  constructor(
    status: number,
    mensagem: string,
    campos: Record<string, string> = {},
    erros: ErroDeDefinicao[] = [],
    impactos: ImpactoNaFicha[] = [],
  ) {
    super(mensagem)
    this.status = status
    this.campos = campos
    this.erros = erros
    this.impactos = impactos
  }
}

/** Disparado quando uma chamada da API responde 401 fora do login: a sessão não vale mais. */
export const EVENTO_SESSAO_EXPIRADA = 'grimorium:sessao-expirada'

async function requisitar<T>(caminho: string, opcoes: RequestInit = {}): Promise<T> {
  const resposta = await fetch(caminho, {
    ...opcoes,
    headers: { 'Content-Type': 'application/json', ...opcoes.headers },
  })

  if (!resposta.ok) {
    // Sessão caiu (expirou ou foi encerrada): o App volta para a tela de entrada.
    // As rotas de /api/auth respondem 401 de propósito (senha errada, sem login) e ficam de fora.
    if (resposta.status === 401 && !caminho.startsWith('/api/auth/')) {
      window.dispatchEvent(new Event(EVENTO_SESSAO_EXPIRADA))
    }
    const corpo = await resposta.json().catch(() => ({}))
    throw new ErroApi(
      resposta.status,
      corpo.detail ?? `Erro ${resposta.status}`,
      corpo.campos ?? {},
      corpo.erros ?? [],
      corpo.impactos ?? [],
    )
  }

  if (resposta.status === 204) {
    return undefined as T
  }
  return resposta.json()
}

export const api = {
  sistemas: () => requisitar<SistemaResumo[]>('/api/sistemas'),
  /** O corpo é o texto do JSON como o mestre enviou; a validação é toda no servidor. */
  importarSistema: (json: string) => requisitar<SistemaResumo>('/api/sistemas', { method: 'POST', body: json }),
  atualizarSistema: (slug: string, json: string, confirmar = false) =>
    requisitar<ResultadoAtualizacaoSistema>(
      `/api/sistemas/${encodeURIComponent(slug)}${confirmar ? '?confirmar=true' : ''}`,
      { method: 'PUT', body: json },
    ),
  arquivarSistema: (slug: string, arquivado: boolean) =>
    requisitar<SistemaResumo>(`/api/sistemas/${encodeURIComponent(slug)}/arquivado`, {
      method: 'PUT',
      body: JSON.stringify({ arquivado }),
    }),
  definicaoSistema: (slug: string) => requisitar<DefinicaoSistema>(`/api/sistemas/${encodeURIComponent(slug)}`),
  fichasDaMesa: (mesaId: string) => requisitar<Ficha[]>(`/api/mesas/${mesaId}/fichas`),
  historicoDaFicha: (mesaId: string, fichaId: string, limite = 100) =>
    requisitar<RegistroAlteracaoFicha[]>(`/api/mesas/${mesaId}/fichas/${fichaId}/historico?limite=${limite}`),
  criarFicha: (mesaId: string, pedido: SalvarFichaPedido) =>
    requisitar<Ficha>(`/api/mesas/${mesaId}/fichas`, { method: 'POST', body: JSON.stringify(pedido) }),
  definirFotoFicha: async (mesaId: string, fichaId: string, imagem: Blob) => {
    const resposta = await fetch(`/api/mesas/${mesaId}/fichas/${fichaId}/foto`, {
      method: 'PUT',
      headers: { 'Content-Type': imagem.type },
      body: imagem,
    })
    if (!resposta.ok) {
      const corpo = await resposta.json().catch(() => ({}))
      throw new ErroApi(resposta.status, corpo.detail ?? `Erro ${resposta.status}`)
    }
    return (await resposta.json()) as Ficha
  },
  removerFotoFicha: (mesaId: string, fichaId: string) =>
    requisitar<Ficha>(`/api/mesas/${mesaId}/fichas/${fichaId}/foto`, { method: 'DELETE' }),
  atualizarFicha: (mesaId: string, fichaId: string, pedido: SalvarFichaPedido) =>
    requisitar<Ficha>(`/api/mesas/${mesaId}/fichas/${fichaId}`, {
      method: 'PUT',
      body: JSON.stringify({ nome: pedido.nome, valoresBase: pedido.valoresBase }),
    }),
  excluirFicha: (mesaId: string, fichaId: string) =>
    requisitar<void>(`/api/mesas/${mesaId}/fichas/${fichaId}`, { method: 'DELETE' }),
  /** Só o mestre. donoId null = a ficha vira NPC. */
  trocarDonoFicha: (mesaId: string, fichaId: string, donoId: string | null) =>
    requisitar<Ficha>(`/api/mesas/${mesaId}/fichas/${fichaId}/dono`, {
      method: 'PUT',
      body: JSON.stringify({ donoId }),
    }),
  preVisualizarFicha: (mesaId: string, valoresBase: ValoresBase, sinal?: AbortSignal) =>
    requisitar<Record<string, number>>(`/api/mesas/${mesaId}/fichas/pre-visualizar`, {
      method: 'POST',
      body: JSON.stringify({ valoresBase }),
      signal: sinal,
    }),
  status: () => requisitar<StatusResponse>('/api/status'),
  provedores: () => requisitar<Provedores>('/api/auth/provedores'),
  eu: () => requisitar<Usuario>('/api/auth/eu'),
  definirEstiloDados: (estilo: EstiloDeDado) =>
    requisitar<Usuario>('/api/auth/eu/estilo-dados', { method: 'PUT', body: JSON.stringify({ estilo }) }),
  cadastrar: (pedido: CadastroPedido) =>
    requisitar<Usuario>('/api/auth/cadastro', { method: 'POST', body: JSON.stringify(pedido) }),
  entrar: (pedido: LoginPedido) =>
    requisitar<Usuario>('/api/auth/login', { method: 'POST', body: JSON.stringify(pedido) }),
  sair: () => requisitar<void>('/api/auth/logout', { method: 'POST' }),
  mesas: () => requisitar<MesaResumo[]>('/api/mesas'),
  mesa: (id: string) => requisitar<MesaDetalhe>(`/api/mesas/${id}`),
  criarMesa: (pedido: CriarMesaPedido) =>
    requisitar<MesaDetalhe>('/api/mesas', { method: 'POST', body: JSON.stringify(pedido) }),
  excluirMesa: (mesaId: string) => requisitar<void>(`/api/mesas/${mesaId}`, { method: 'DELETE' }),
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
  aplicarPavor: (mesaId: string, fichaId: string) =>
    requisitar<EstadoFicha>(`/api/mesas/${mesaId}/estados/${fichaId}/pavor`, { method: 'POST' }),
  removerPavor: (mesaId: string, fichaId: string) =>
    requisitar<EstadoFicha>(`/api/mesas/${mesaId}/estados/${fichaId}/pavor`, { method: 'DELETE' }),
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
  rolagensDaMesa: (mesaId: string, limite = 50) =>
    requisitar<Rolagem[]>(`/api/mesas/${mesaId}/rolagens?limite=${limite}`),
  rolarExpressao: (mesaId: string, pedido: RolarExpressaoPedido) =>
    requisitar<Rolagem>(`/api/mesas/${mesaId}/rolagens`, {
      method: 'POST',
      body: JSON.stringify(pedido),
    }),
  rolarCampo: (mesaId: string, pedido: RolarCampoPedido) =>
    requisitar<Rolagem>(`/api/mesas/${mesaId}/rolagens/campo`, {
      method: 'POST',
      body: JSON.stringify(pedido),
    }),
  registrarRolagemTts: (mesaId: string, pedido: RegistrarRolagemTtsPedido) =>
    requisitar<Rolagem>(`/api/mesas/${mesaId}/rolagens/tts`, {
      method: 'POST',
      body: JSON.stringify(pedido),
    }),
  atualizarRolagem: (mesaId: string, rolagemId: string, pedido: AtualizarRolagemPedido) =>
    requisitar<Rolagem>(`/api/mesas/${mesaId}/rolagens/${rolagemId}`, {
      method: 'PUT',
      body: JSON.stringify(pedido),
    }),
  removerRolagem: (mesaId: string, rolagemId: string) =>
    requisitar<void>(`/api/mesas/${mesaId}/rolagens/${rolagemId}`, {
      method: 'DELETE',
    }),
}

/** Endereço que inicia o login com Discord (redireciona para o Discord). */
export const URL_LOGIN_DISCORD = '/oauth2/authorization/discord'

/** URL da foto de uma ficha; muda a cada troca, então o navegador pode guardar a imagem. */
export function urlDaFoto(mesaId: string, fichaId: string, fotoVersao?: number | null): string | null {
  return fotoVersao ? `/api/mesas/${mesaId}/fichas/${fichaId}/foto?v=${fotoVersao}` : null
}
