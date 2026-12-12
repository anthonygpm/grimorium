import {
  ActionIcon,
  Badge,
  Button,
  Checkbox,
  Group,
  Loader,
  Menu,
  Modal,
  NumberInput,
  SegmentedControl,
  Select,
  Stack,
  Tabs,
  Text,
  TextInput,
} from '@mantine/core'
import { IconDots } from '@tabler/icons-react'
import { useEffect, useMemo, useState, type FormEvent } from 'react'

import {
  api,
  type DefinicaoSistema,
  ErroApi,
  type EstadoFicha,
  type GrupoDadosRolados,
  type ModoRolagem,
  type Papel,
  type Rolagem,
} from '../api.ts'
import { BandejaDeDados } from '../dados/BandejaDeDados.tsx'
import { criticoDe } from '../dados/rolagem.ts'
import { type EscolhaDoPavor, reduzirPavor, SEM_CONTROLE } from '../dados/pavor.ts'
import { ControleDoPavor } from './ControleDoPavor.tsx'

interface Props {
  mesaId: string
  usuarioId: string
  meuPapel: Papel
  estados: EstadoFicha[]
  rolagens: Rolagem[]
  /** Rolagem que acabou de acontecer; null se a bandeja só mostra a última do histórico. */
  aoVivoId: string | null
  carregando: boolean
  aoRegistrarRolagem: (rolagem: Rolagem) => void
  aoAtualizarRolagem: (rolagem: Rolagem) => void
  aoRemoverRolagem: (rolagemId: string) => void
  /** Definição do sistema da mesa: diz o que a aba "Da ficha" oferece e como cada item rola. */
  definicao: DefinicaoSistema | null
}

interface OpcaoDeCampo {
  value: string
  label: string
  /** Modelo declarado pelo sistema; ausente = 1d20 + valor. */
  rolagem?: string
  /** É um teste: o dado de pavor, se a ficha tiver, rola junto. */
  teste?: boolean
}

/** Troca {chave} pelos valores calculados da ficha, como o servidor faz. */
function resolverRolagem(modelo: string, valores: Record<string, number>): string {
  return modelo
    .replace(/\{([a-z][a-z0-9_]*)\}/g, (_, chave: string) => String(valores[chave] ?? 0))
    .replace(/\s+/g, '')
    .replace(/\+-/g, '-')
    .replace(/--/g, '+')
}

/** "1d{fisico}+1d{luta}" vira "1d(Físico) + 1d(Luta)" para mostrar antes de os valores carregarem. */
function descreverRolagem(modelo: string, rotulos: Record<string, string>): string {
  return modelo
    .replace(/\s+/g, '')
    .replace(/\{([a-z][a-z0-9_]*)\}/g, (_, chave: string) => `(${rotulos[chave] ?? chave})`)
    .replace(/([+-])/g, ' $1 ')
    .trim()
}

/** Vantagem e desvantagem só valem para um único dado (ex.: 1d20+5). */
function aceitaVantagem(modelo: string | undefined): boolean {
  if (!modelo) {
    return true
  }
  const dados = modelo.replace(/\s+/g, '').match(/(\d*)d(\{[a-z0-9_]+\}|\d+)/g) ?? []
  return dados.length === 1 && /^1?d/.test(dados[0])
}

const CAMPOS_DND5E: OpcaoDeCampo[] = [
  { value: 'iniciativa', label: 'Iniciativa' },
  { value: 'atletismo', label: 'Atletismo (FOR)' },
  { value: 'acrobacia', label: 'Acrobacia (DES)' },
  { value: 'furtividade', label: 'Furtividade (DES)' },
  { value: 'prestidigitacao', label: 'Prestidigitação (DES)' },
  { value: 'arcanismo', label: 'Arcanismo (INT)' },
  { value: 'historia', label: 'História (INT)' },
  { value: 'investigacao', label: 'Investigação (INT)' },
  { value: 'natureza', label: 'Natureza (INT)' },
  { value: 'religiao', label: 'Religião (INT)' },
  { value: 'intuicao', label: 'Intuição (SAB)' },
  { value: 'lidar_com_animais', label: 'Lidar com Animais (SAB)' },
  { value: 'medicina', label: 'Medicina (SAB)' },
  { value: 'percepcao', label: 'Percepção (SAB)' },
  { value: 'sobrevivencia', label: 'Sobrevivência (SAB)' },
  { value: 'atuacao', label: 'Atuação (CAR)' },
  { value: 'enganacao', label: 'Enganação (CAR)' },
  { value: 'intimidacao', label: 'Intimidação (CAR)' },
  { value: 'persuasao', label: 'Persuasão (CAR)' },
  { value: 'salvaguarda_forca', label: 'Salvaguarda de Força' },
  { value: 'salvaguarda_destreza', label: 'Salvaguarda de Destreza' },
  { value: 'salvaguarda_constituicao', label: 'Salvaguarda de Constituição' },
  { value: 'salvaguarda_inteligencia', label: 'Salvaguarda de Inteligência' },
  { value: 'salvaguarda_sabedoria', label: 'Salvaguarda de Sabedoria' },
  { value: 'salvaguarda_carisma', label: 'Salvaguarda de Carisma' },
  { value: 'mod_forca', label: 'Modificador de Força' },
  { value: 'mod_destreza', label: 'Modificador de Destreza' },
  { value: 'mod_constituicao', label: 'Modificador de Constituição' },
  { value: 'mod_inteligencia', label: 'Modificador de Inteligência' },
  { value: 'mod_sabedoria', label: 'Modificador de Sabedoria' },
  { value: 'mod_carisma', label: 'Modificador de Carisma' },
]

/** Dados que se rolam com um toque. */
const DADOS_RAPIDOS = [4, 6, 8, 10, 12, 20, 100]

const OPCOES_MODO = [
  { label: 'Normal', value: 'NORMAL' },
  { label: 'Vantagem', value: 'VANTAGEM' },
  { label: 'Desvantagem', value: 'DESVANTAGEM' },
]

const ROTULO_MODO: Record<ModoRolagem, string> = {
  NORMAL: 'Normal',
  VANTAGEM: 'Vantagem',
  DESVANTAGEM: 'Desvantagem',
}

/** Os valores de um grupo de dados; na vantagem ou desvantagem, o descartado aparece riscado. */
function ValoresDoGrupo({ grupo, modo, primeiro }: { grupo: GrupoDadosRolados; modo: ModoRolagem; primeiro: boolean }) {
  const sinal = grupo.sinal < 0 ? '− ' : primeiro ? '' : '+ '
  if (modo !== 'NORMAL' && grupo.valores.length === 2 && grupo.escolhidos.length === 1) {
    const escolhido = grupo.escolhidos[0]
    const outro = grupo.valores[0] === escolhido ? grupo.valores[1] : grupo.valores[0]
    return (
      <span>
        {sinal}
        {escolhido} <s>{outro}</s>
      </span>
    )
  }
  // Dados anulados pelo dado de pavor aparecem riscados.
  const restantes = [...grupo.escolhidos]
  const itens = grupo.valores.map((valor, i) => {
    const posicao = restantes.indexOf(valor)
    if (posicao >= 0) {
      restantes.splice(posicao, 1)
      return <span key={i}>{valor}</span>
    }
    return <s key={i}>{valor}</s>
  })
  const juntos = itens.flatMap((item, i) => (i === 0 ? [item] : [' + ', item]))
  return (
    <span>
      {sinal}
      {grupo.valores.length > 1 ? <>({juntos})</> : juntos}
    </span>
  )
}

function DetalhesDaRolagem({ rolagem }: { rolagem: Rolagem }) {
  return (
    <span className="rolagem-conta">
      <span>{rolagem.expressao}:</span>
      {rolagem.dadosRolados
        .filter((grupo) => !grupo.pavor)
        .map((grupo, i) => (
          <ValoresDoGrupo key={i} grupo={grupo} modo={rolagem.modo} primeiro={i === 0} />
        ))}
      {rolagem.modificador !== 0 && (
        <span>
          {rolagem.modificador > 0 ? '+' : '−'} {Math.abs(rolagem.modificador)}
        </span>
      )}
      {rolagem.dadosRolados
        .filter((grupo) => grupo.pavor)
        .map((grupo, i) => (
          <span key={`pavor-${i}`} className="rolagem-pavor">
            · {rolagem.pavorAbracado ? 'pavor abraçado' : 'pavor'} d{grupo.lados}: {grupo.valores[0]}
            {rolagem.pavorPassos ? ` (controlado, −${rolagem.pavorPassos} passo${rolagem.pavorPassos > 1 ? 's' : ''})` : ''}
            {rolagem.pavorVencido ? ' · venceu o medo!' : ''}
          </span>
        ))}
    </span>
  )
}

interface DadoSlot {
  lados: number
  rotulo: string
}

function extrairDadosEsperados(expressao: string, modo: ModoRolagem): DadoSlot[] {
  const limpa = expressao.replace(/\s+/g, '').toLowerCase()
  const regex = /([+-]?)(?:(\d*)d(\d+)|(\d+))/g
  const slots: DadoSlot[] = []
  let cursor = 0
  let match: RegExpExecArray | null

  while ((match = regex.exec(limpa)) !== null) {
    if (match.index !== cursor) {
      return []
    }
    if (cursor > 0 && !match[1]) {
      return []
    }
    cursor = regex.lastIndex
    if (match[3]) {
      const qtd = match[2] ? Number.parseInt(match[2], 10) : 1
      const lados = Number.parseInt(match[3], 10)
      if (!Number.isFinite(qtd) || !Number.isFinite(lados) || qtd < 1 || qtd > 100 || lados < 2) {
        return []
      }
      for (let i = 0; i < qtd; i++) {
        slots.push({ lados, rotulo: `d${lados}` })
      }
    }
  }

  if (cursor !== limpa.length || slots.length === 0) {
    return []
  }

  if (modo !== 'NORMAL' && slots.length === 1) {
    const unico = slots[0]
    return [unico, unico]
  }
  return slots
}

function slotsDeRolagemSalva(rolagem: Rolagem): DadoSlot[] {
  const slots: DadoSlot[] = []
  for (const grupo of rolagem.dadosRolados) {
    for (let i = 0; i < grupo.valores.length; i++) {
      slots.push({ lados: grupo.lados, rotulo: `d${grupo.lados}` })
    }
  }
  return slots
}

export function PainelRolagens({
  mesaId,
  usuarioId,
  meuPapel,
  estados,
  rolagens,
  aoVivoId,
  carregando,
  aoRegistrarRolagem,
  aoAtualizarRolagem,
  aoRemoverRolagem,
  definicao,
}: Props) {
  const [expressao, setExpressao] = useState('1d20')
  const [rotuloExpressao, setRotuloExpressao] = useState('')
  const [modoExpressao, setModoExpressao] = useState<ModoRolagem>('NORMAL')
  const [secretaExpressao, setSecretaExpressao] = useState(false)

  const fichasEditaveis = estados.filter((e) => meuPapel === 'MESTRE' || e.donoId === usuarioId)
  const [fichaId, setFichaId] = useState<string | null>(null)
  const [chaveCampo, setChaveCampo] = useState<string>('percepcao')
  const [bonusExtra, setBonusExtra] = useState(0)
  const [modoCampo, setModoCampo] = useState<ModoRolagem>('NORMAL')
  const [secretaCampo, setSecretaCampo] = useState(false)

  const [ttsOrigemTipo, setTtsOrigemTipo] = useState<'campo' | 'expressao'>('campo')
  const [ttsExpressao, setTtsExpressao] = useState('1d20')
  const [ttsRotulo, setTtsRotulo] = useState('')
  const [ttsChaveCampo, setTtsChaveCampo] = useState<string>('percepcao')
  const [ttsBonusExtra, setTtsBonusExtra] = useState(0)
  const [ttsModo, setTtsModo] = useState<ModoRolagem>('NORMAL')
  const [ttsValoresDados, setTtsValoresDados] = useState<number[]>([10, 10])
  const [ttsMomentoEspecial, setTtsMomentoEspecial] = useState(false)
  const [ttsSecreta, setTtsSecreta] = useState(false)

  const [editando, setEditando] = useState<Rolagem | null>(null)
  const [editRotulo, setEditRotulo] = useState('')
  const [editMomentoEspecial, setEditMomentoEspecial] = useState(false)
  const [editValoresDados, setEditValoresDados] = useState<number[]>([])
  const [erroEdicao, setErroEdicao] = useState<string | null>(null)
  const [salvandoEdicao, setSalvandoEdicao] = useState(false)
  const [removendoId, setRemovendoId] = useState<string | null>(null)

  const [rolando, setRolando] = useState(false)
  // O histórico só conta o total depois que os dados param na bandeja.
  const [pousadaId, setPousadaId] = useState<string | null>(null)
  const [erro, setErro] = useState<string | null>(null)

  const fichaAtivaId =
    fichaId && fichasEditaveis.some((f) => f.fichaId === fichaId)
      ? fichaId
      : (fichasEditaveis[0]?.fichaId ?? null)

  // O que a aba "Da ficha" oferece: o que o sistema declara como rolável; sem nada declarado, a lista do D&D 5e.
  const { opcoesDeCampo, rotulos } = useMemo(() => {
    const rotulosDoSistema: Record<string, string> = {}
    const declaradas: OpcaoDeCampo[] = []
    for (const item of [...(definicao?.campos ?? []), ...(definicao?.derivados ?? [])]) {
      rotulosDoSistema[item.chave] = item.rotulo
      if (item.rolagem) {
        declaradas.push({ value: item.chave, label: item.rotulo, rolagem: item.rolagem, teste: item.teste === true })
      }
    }
    return { opcoesDeCampo: declaradas.length > 0 ? declaradas : CAMPOS_DND5E, rotulos: rotulosDoSistema }
  }, [definicao])
  const usaRolagemDeclarada = opcoesDeCampo.some((o) => o.rolagem)
  const opcaoDe = (chave: string) => opcoesDeCampo.find((o) => o.value === chave) ?? opcoesDeCampo[0]
  const campoAtivo = opcaoDe(chaveCampo)
  const ttsCampoAtivo = opcaoDe(ttsChaveCampo)

  // Valores calculados da ficha escolhida, para mostrar a rolagem real (ex.: 1d8+1d6) e os dados do TTS.
  const [calculados, setCalculados] = useState<Record<string, Record<string, number>>>({})
  const versaoDosEstados = estados.map((e) => e.atualizadoEm).join('|')
  useEffect(() => {
    if (!usaRolagemDeclarada) {
      return
    }
    let ativo = true
    api
      .fichasDaMesa(mesaId)
      .then((fichas) => {
        if (ativo) {
          setCalculados(Object.fromEntries(fichas.map((f) => [f.id, f.calculados])))
        }
      })
      .catch(() => undefined)
    return () => {
      ativo = false
    }
  }, [mesaId, usaRolagemDeclarada, versaoDosEstados])

  function expressaoDoCampo(opcao: OpcaoDeCampo | undefined, bonus: number): string | null {
    const valores = fichaAtivaId ? calculados[fichaAtivaId] : undefined
    if (!opcao?.rolagem || !valores) {
      return null
    }
    const base = resolverRolagem(opcao.rolagem, valores)
    return bonus === 0 ? base : `${base}${bonus > 0 ? '+' : ''}${bonus}`
  }
  // Dado de pavor de quem está com ele (estado ao vivo), se o sistema tem pavor e a opção é um teste.
  const regraDoPavor = definicao?.dadoDePavor ?? null
  const estadoAtivo = estados.find((e) => e.fichaId === fichaAtivaId)
  function pavorDoCampo(opcao: OpcaoDeCampo | undefined): number | null {
    const faces = estadoAtivo?.dadoDePavor
    return regraDoPavor && opcao?.teste && faces ? faces : null
  }
  const disponivelParaPavor = regraDoPavor?.recurso
    ? (estadoAtivo?.recursos.find((r) => r.chave === regraDoPavor.recurso)?.disponivel ?? null)
    : null
  const [escolhaPavor, setEscolhaPavor] = useState<EscolhaDoPavor>(SEM_CONTROLE)
  const [ttsEscolhaPavor, setTtsEscolhaPavor] = useState<EscolhaDoPavor>(SEM_CONTROLE)
  const expressaoCampo = expressaoDoCampo(campoAtivo, bonusExtra)
  const expressaoTtsCampo = expressaoDoCampo(ttsCampoAtivo, ttsBonusExtra)
  const pavorCampo = pavorDoCampo(campoAtivo)
  const pavorTtsCampo = pavorDoCampo(ttsCampoAtivo)
  // A escolha vale para o dado de agora; se o dado mudou (ou sumiu), volta a "sem controle".
  const escolhaPavorValida = pavorCampo ? escolhaPavor : SEM_CONTROLE
  const ttsEscolhaPavorValida = pavorTtsCampo ? ttsEscolhaPavor : SEM_CONTROLE
  const facesTtsPavor = pavorTtsCampo ? reduzirPavor(pavorTtsCampo, ttsEscolhaPavorValida.passos) : null
  const modoCampoEfetivo: ModoRolagem = aceitaVantagem(campoAtivo?.rolagem) ? modoCampo : 'NORMAL'
  const ttsModoEfetivo: ModoRolagem =
    ttsOrigemTipo === 'campo' && !aceitaVantagem(ttsCampoAtivo?.rolagem) ? 'NORMAL' : ttsModo

  const ttsTipoEfetivo = ttsOrigemTipo === 'campo' && fichaAtivaId ? 'campo' : 'expressao'
  const ttsSlots = useMemo(() => {
    if (ttsTipoEfetivo === 'campo') {
      if (ttsCampoAtivo?.rolagem) {
        // Os dados vêm da rolagem declarada, com os valores da ficha (vazio até carregar).
        if (!expressaoTtsCampo) {
          return []
        }
        const doTeste = extrairDadosEsperados(expressaoTtsCampo, 'NORMAL')
        // O dado de pavor vem por último, como o servidor espera (já reduzido, se controlado).
        return facesTtsPavor
          ? [
              ...doTeste,
              {
                lados: facesTtsPavor,
                rotulo: ttsEscolhaPavorValida.abracar ? `bônus d${facesTtsPavor}` : `pavor d${facesTtsPavor}`,
              },
            ]
          : doTeste
      }
      return ttsModoEfetivo === 'NORMAL' ? [{ lados: 20, rotulo: 'd20' }] : [
        { lados: 20, rotulo: 'd20' },
        { lados: 20, rotulo: 'd20' },
      ]
    }
    return extrairDadosEsperados(ttsExpressao, ttsModoEfetivo)
  }, [ttsTipoEfetivo, ttsModoEfetivo, ttsExpressao, ttsCampoAtivo, expressaoTtsCampo, facesTtsPavor, ttsEscolhaPavorValida.abracar])

  const editSlots = useMemo(() => (editando ? slotsDeRolagemSalva(editando) : []), [editando])

  function atualizarDadoTts(indice: number, valor: number) {
    setTtsValoresDados((atuais) => {
      const proximos = Array.from({ length: Math.max(atuais.length, ttsSlots.length) }, (_, i) => atuais[i] ?? 1)
      proximos[indice] = valor
      return proximos
    })
  }

  function abrirEdicao(rolagem: Rolagem) {
    setEditando(rolagem)
    setEditRotulo(rolagem.rotulo ?? '')
    setEditMomentoEspecial(rolagem.momentoEspecial)
    setEditValoresDados(rolagem.dadosRolados.flatMap((g) => g.valores))
    setErroEdicao(null)
  }

  async function enviarTts(e: FormEvent) {
    e.preventDefault()
    if (ttsSlots.length === 0) {
      setErro('Informe uma expressão válida (ex.: 1d20+5, 2d6) para digitar os dados.')
      return
    }
    const valores = ttsSlots.map((_, idx) => ttsValoresDados[idx] ?? 1)
    setErro(null)
    setRolando(true)
    try {
      const nova = await api.registrarRolagemTts(
        mesaId,
        ttsTipoEfetivo === 'campo' && fichaAtivaId
          ? {
              fichaId: fichaAtivaId,
              chave: ttsCampoAtivo?.value ?? ttsChaveCampo,
              modo: ttsModoEfetivo,
              bonusExtra: ttsBonusExtra,
              valoresDados: valores,
              rotulo: ttsRotulo.trim() || null,
              momentoEspecial: ttsMomentoEspecial,
              secreta: meuPapel === 'MESTRE' && ttsSecreta,
              controlarPavor: ttsEscolhaPavorValida.passos,
              abracarPavor: ttsEscolhaPavorValida.abracar,
            }
          : {
              expressao: ttsExpressao.trim(),
              modo: ttsModoEfetivo,
              valoresDados: valores,
              rotulo: ttsRotulo.trim() || null,
              momentoEspecial: ttsMomentoEspecial,
              secreta: meuPapel === 'MESTRE' && ttsSecreta,
            },
      )
      aoRegistrarRolagem(nova)
      setTtsMomentoEspecial(false)
      setTtsEscolhaPavor(SEM_CONTROLE)
    } catch (err) {
      setErro(err instanceof ErroApi ? err.message : 'Não foi possível registrar a rolagem do TTS.')
    } finally {
      setRolando(false)
    }
  }

  async function salvarEdicao(e: FormEvent) {
    e.preventDefault()
    if (!editando) {
      return
    }
    setErroEdicao(null)
    setSalvandoEdicao(true)
    try {
      const atualizada = await api.atualizarRolagem(mesaId, editando.id, {
        rotulo: editRotulo.trim(),
        momentoEspecial: editMomentoEspecial,
        ...(editando.origem === 'TTS'
          ? { valoresDados: editSlots.map((_, idx) => editValoresDados[idx] ?? 1) }
          : {}),
      })
      aoAtualizarRolagem(atualizada)
      setEditando(null)
    } catch (err) {
      setErroEdicao(err instanceof ErroApi ? err.message : 'Não foi possível atualizar a rolagem.')
    } finally {
      setSalvandoEdicao(false)
    }
  }

  async function remover(rolagemId: string) {
    setErro(null)
    setRemovendoId(rolagemId)
    try {
      await api.removerRolagem(mesaId, rolagemId)
      aoRemoverRolagem(rolagemId)
    } catch (err) {
      setErro(err instanceof ErroApi ? err.message : 'Não foi possível remover a rolagem.')
    } finally {
      setRemovendoId(null)
    }
  }

  function enviarExpressao(e: FormEvent) {
    e.preventDefault()
    void rolarExpressao(expressao.trim())
  }

  async function rolarExpressao(alvo: string) {
    if (!alvo) {
      return
    }
    setErro(null)
    setRolando(true)
    try {
      const nova = await api.rolarExpressao(mesaId, {
        expressao: alvo,
        modo: modoExpressao,
        rotulo: rotuloExpressao.trim() || null,
        secreta: meuPapel === 'MESTRE' && secretaExpressao,
      })
      aoRegistrarRolagem(nova)
    } catch (err) {
      setErro(err instanceof ErroApi ? err.message : 'Não foi possível realizar a rolagem.')
    } finally {
      setRolando(false)
    }
  }

  async function enviarCampo(e: FormEvent) {
    e.preventDefault()
    if (!fichaAtivaId) {
      return
    }
    setErro(null)
    setRolando(true)
    try {
      const nova = await api.rolarCampo(mesaId, {
        fichaId: fichaAtivaId,
        chave: campoAtivo?.value ?? chaveCampo,
        modo: modoCampoEfetivo,
        bonusExtra,
        secreta: meuPapel === 'MESTRE' && secretaCampo,
        controlarPavor: escolhaPavorValida.passos,
        abracarPavor: escolhaPavorValida.abracar,
      })
      aoRegistrarRolagem(nova)
      setEscolhaPavor(SEM_CONTROLE)
    } catch (err) {
      setErro(err instanceof ErroApi ? err.message : 'Não foi possível rolar o campo da ficha.')
    } finally {
      setRolando(false)
    }
  }

  return (
    <div className="rolagens">
      <BandejaDeDados
        rolagem={rolagens[0] ?? null}
        animar={rolagens.length > 0 && rolagens[0].id === aoVivoId}
        aoPousar={setPousadaId}
      />

      <div className="rolagens-controles">
        <Tabs defaultValue="expressao">
          <Tabs.List grow>
            <Tabs.Tab value="expressao">Dados</Tabs.Tab>
            <Tabs.Tab value="campo">Da ficha</Tabs.Tab>
            <Tabs.Tab value="tts">Do TTS</Tabs.Tab>
          </Tabs.List>

          <Tabs.Panel value="expressao" pt="sm">
            <form onSubmit={enviarExpressao}>
              <Stack gap="sm">
                <div className="dados-rapidos" role="group" aria-label="Rolar um dado">
                  {DADOS_RAPIDOS.map((lados) => (
                    <button
                      key={lados}
                      type="button"
                      disabled={rolando}
                      aria-label={`Rolar 1d${lados}`}
                      onClick={() => void rolarExpressao(`1d${lados}`)}
                    >
                      d{lados}
                    </button>
                  ))}
                </div>
                <div className="rolar">
                  <TextInput
                    label="Expressão"
                    placeholder="Ex.: 1d20+5, 2d6"
                    value={expressao}
                    onChange={(e) => setExpressao(e.currentTarget.value)}
                  />
                  <Button type="submit" loading={rolando} disabled={!expressao.trim()}>
                    Rolar
                  </Button>
                </div>
                <TextInput
                  aria-label="Rótulo (opcional)"
                  placeholder="Rótulo, ex.: Ataque com espada"
                  value={rotuloExpressao}
                  onChange={(e) => setRotuloExpressao(e.currentTarget.value)}
                />
                <SegmentedControl
                  size="xs"
                  fullWidth
                  data={OPCOES_MODO}
                  value={modoExpressao}
                  onChange={(v) => setModoExpressao(v as ModoRolagem)}
                />
                {meuPapel === 'MESTRE' && (
                  <Checkbox
                    label="Rolagem secreta (só você vê)"
                    checked={secretaExpressao}
                    onChange={(e) => setSecretaExpressao(e.currentTarget.checked)}
                  />
                )}
              </Stack>
            </form>
          </Tabs.Panel>

          <Tabs.Panel value="campo" pt="sm">
            {fichasEditaveis.length === 0 ? (
              <Text c="dimmed" size="sm">
                Adicione uma ficha ao grupo para rolar atributos ou perícias.
              </Text>
            ) : (
              <form onSubmit={enviarCampo}>
                <Stack gap="sm">
                  <Group align="flex-end" wrap="wrap">
                    <Select
                      label="Personagem"
                      data={fichasEditaveis.map((f) => ({ value: f.fichaId, label: f.nomePersonagem }))}
                      value={fichaAtivaId}
                      onChange={setFichaId}
                      allowDeselect={false}
                      style={{ flex: 1, minWidth: 160 }}
                    />
                    <Select
                      label="Atributo / Perícia"
                      data={opcoesDeCampo}
                      value={campoAtivo?.value ?? null}
                      onChange={(v) => v && setChaveCampo(v)}
                      searchable
                      allowDeselect={false}
                      style={{ flex: 1, minWidth: 200 }}
                    />
                    <NumberInput
                      label="Bônus extra"
                      value={bonusExtra}
                      onChange={(v) => setBonusExtra(typeof v === 'number' ? v : Number(v) || 0)}
                      w={105}
                    />
                    <Button type="submit" loading={rolando}>
                      {campoAtivo?.rolagem ? 'Rolar' : 'Rolar d20'}
                    </Button>
                  </Group>
                  {campoAtivo?.rolagem && (
                    <Text size="xs" c="dimmed">
                      Rola {expressaoCampo ?? descreverRolagem(campoAtivo.rolagem, rotulos)}
                      {pavorCampo &&
                        (escolhaPavorValida.abracar
                          ? ` + d${pavorCampo} bônus (pavor abraçado)`
                          : ` + dado de pavor d${reduzirPavor(pavorCampo, escolhaPavorValida.passos)} (anula os menores)`)}
                    </Text>
                  )}
                  {pavorCampo && regraDoPavor && (
                    <ControleDoPavor
                      faces={pavorCampo}
                      regra={regraDoPavor}
                      disponivel={disponivelParaPavor}
                      escolha={escolhaPavorValida}
                      aoEscolher={setEscolhaPavor}
                    />
                  )}

                  <Group justify="space-between" align="center" wrap="wrap">
                    {aceitaVantagem(campoAtivo?.rolagem) && (
                      <SegmentedControl
                        size="xs"
                        w="100%"
                        data={OPCOES_MODO}
                        value={modoCampo}
                        onChange={(v) => setModoCampo(v as ModoRolagem)}
                      />
                    )}
                    {meuPapel === 'MESTRE' && (
                      <Checkbox
                        label="Rolagem secreta (só você vê)"
                        checked={secretaCampo}
                        onChange={(e) => setSecretaCampo(e.currentTarget.checked)}
                      />
                    )}
                  </Group>
                </Stack>
              </form>
            )}
          </Tabs.Panel>

          <Tabs.Panel value="tts" pt="sm">
            <form onSubmit={enviarTts}>
              <Stack gap="sm">
                <Group justify="space-between" align="center" wrap="wrap">
                  <SegmentedControl
                    size="xs"
                    data={[
                      ...(fichaAtivaId ? [{ label: 'Campo da ficha', value: 'campo' }] : []),
                      { label: 'Expressão', value: 'expressao' },
                    ]}
                    value={ttsTipoEfetivo}
                    onChange={(v) => setTtsOrigemTipo(v as 'campo' | 'expressao')}
                  />
                  {(ttsTipoEfetivo !== 'campo' || aceitaVantagem(ttsCampoAtivo?.rolagem)) && (
                    <SegmentedControl
                      size="xs"
                      w="100%"
                      data={OPCOES_MODO}
                      value={ttsModo}
                      onChange={(v) => setTtsModo(v as ModoRolagem)}
                    />
                  )}
                </Group>

                {ttsTipoEfetivo === 'campo' && fichaAtivaId ? (
                  <Group align="flex-end" wrap="wrap">
                    <Select
                      label="Personagem"
                      data={fichasEditaveis.map((f) => ({ value: f.fichaId, label: f.nomePersonagem }))}
                      value={fichaAtivaId}
                      onChange={setFichaId}
                      allowDeselect={false}
                      style={{ flex: 1, minWidth: 160 }}
                    />
                    <Select
                      label="Ação / Perícia"
                      data={opcoesDeCampo}
                      value={ttsCampoAtivo?.value ?? null}
                      onChange={(v) => v && setTtsChaveCampo(v)}
                      searchable
                      allowDeselect={false}
                      style={{ flex: 1, minWidth: 200 }}
                    />
                    <NumberInput
                      label="Bônus extra"
                      value={ttsBonusExtra}
                      onChange={(v) => setTtsBonusExtra(typeof v === 'number' ? v : Number(v) || 0)}
                      w={105}
                    />
                    {pavorTtsCampo && regraDoPavor && (
                      <div style={{ flexBasis: '100%' }}>
                        <ControleDoPavor
                          faces={pavorTtsCampo}
                          regra={regraDoPavor}
                          disponivel={disponivelParaPavor}
                          escolha={ttsEscolhaPavorValida}
                          aoEscolher={setTtsEscolhaPavor}
                        />
                      </div>
                    )}
                  </Group>
                ) : (
                  <Group align="flex-end" wrap="wrap">
                    <TextInput
                      label="Expressão"
                      placeholder="Ex.: 1d20+5, 2d6"
                      value={ttsExpressao}
                      onChange={(e) => setTtsExpressao(e.currentTarget.value)}
                      style={{ flex: 1, minWidth: 160 }}
                    />
                  </Group>
                )}

                <Group align="flex-end" wrap="wrap">
                  <TextInput
                    label="Rótulo (opcional)"
                    placeholder="Ex.: Ataque crítico no tabuleiro"
                    value={ttsRotulo}
                    onChange={(e) => setTtsRotulo(e.currentTarget.value)}
                    style={{ flex: 1, minWidth: 200 }}
                  />
                  {ttsSlots.map((slot, idx) => (
                    <NumberInput
                      key={`${slot.rotulo}-${idx}`}
                      label={`Dado ${idx + 1} (${slot.rotulo})`}
                      description={`1 a ${slot.lados}`}
                      value={ttsValoresDados[idx] ?? 1}
                      onChange={(v) => atualizarDadoTts(idx, typeof v === 'number' ? v : Number(v) || 0)}
                      allowDecimal={false}
                      clampBehavior="none"
                      w={115}
                    />
                  ))}
                  <Button type="submit" loading={rolando} disabled={ttsSlots.length === 0}>
                    Registrar rolagem do TTS
                  </Button>
                </Group>

                <Group justify="space-between" align="center" wrap="wrap">
                  <Checkbox
                    label="Momento especial"
                    checked={ttsMomentoEspecial}
                    onChange={(e) => setTtsMomentoEspecial(e.currentTarget.checked)}
                  />
                  {meuPapel === 'MESTRE' && (
                    <Checkbox
                      label="Rolagem secreta (só você vê)"
                      checked={ttsSecreta}
                      onChange={(e) => setTtsSecreta(e.currentTarget.checked)}
                    />
                  )}
                </Group>
              </Stack>
            </form>
          </Tabs.Panel>
        </Tabs>

        {erro && (
          <Text c="vermelhao" size="sm" role="alert">
            {erro}
          </Text>
        )}
      </div>

      <div className="rolagens-historico">
        <h2 className="subtitulo">Histórico da mesa</h2>
        {carregando ? (
          <Loader size="sm" />
        ) : rolagens.length === 0 ? (
          <p className="apagado">Nenhuma rolagem registrada nesta mesa ainda.</p>
        ) : (
          <ol className="linhas">
            {rolagens.map((rolagem) => {
              const girando = rolagem.id === aoVivoId && pousadaId !== rolagem.id
              const temSelo =
                rolagem.origem === 'TTS' || rolagem.momentoEspecial || rolagem.modo !== 'NORMAL' || rolagem.secreta
              return (
                <li
                  key={rolagem.id}
                  className="rolagem"
                  data-critico={(!girando && criticoDe(rolagem)) || undefined}
                >
                  <div className="rolagem-texto">
                    <p>
                      <strong>{rolagem.autorNome}</strong>
                      {rolagem.rotulo && <span>{rolagem.rotulo}</span>}
                    </p>
                    {!girando && <DetalhesDaRolagem rolagem={rolagem} />}
                    {temSelo && (
                      <span className="rolagem-selos">
                        {rolagem.momentoEspecial && <Badge color="ouro">Momento especial</Badge>}
                        {rolagem.modo !== 'NORMAL' && (
                          <Badge color={rolagem.modo === 'VANTAGEM' ? 'verdete' : 'ambar'}>
                            {ROTULO_MODO[rolagem.modo]}
                          </Badge>
                        )}
                        {rolagem.secreta && <Badge color="murice">Secreta</Badge>}
                        {rolagem.origem === 'TTS' && <Badge color="lapis">TTS</Badge>}
                      </span>
                    )}
                  </div>
                  <span className="rolagem-total">{girando ? '…' : rolagem.total}</span>
                  {meuPapel === 'MESTRE' && (
                    <Menu position="bottom-end" withinPortal>
                      <Menu.Target>
                        <ActionIcon
                          variant="subtle"
                          color="pedra"
                          aria-label={`Ações da rolagem de ${rolagem.autorNome}`}
                          loading={removendoId === rolagem.id}
                        >
                          <IconDots size={18} aria-hidden />
                        </ActionIcon>
                      </Menu.Target>
                      <Menu.Dropdown>
                        <Menu.Item onClick={() => abrirEdicao(rolagem)}>Editar</Menu.Item>
                        <Menu.Item color="vermelhao" onClick={() => void remover(rolagem.id)}>
                          Remover
                        </Menu.Item>
                      </Menu.Dropdown>
                    </Menu>
                  )}
                </li>
              )
            })}
          </ol>
        )}
      </div>

      <Modal opened={editando !== null} onClose={() => setEditando(null)} title="Editar rolagem">
        {editando && (
          <form onSubmit={salvarEdicao}>
            <Stack gap="sm">
              <Text size="xs" c="dimmed">
                {editando.autorNome} rolou {editando.expressao}
              </Text>
              <TextInput
                label="Rótulo"
                value={editRotulo}
                onChange={(e) => setEditRotulo(e.currentTarget.value)}
                maxLength={80}
              />
              {editando.origem === 'TTS' && (
                <Group wrap="wrap">
                  {editSlots.map((slot, idx) => (
                    <NumberInput
                      key={`edit-${slot.rotulo}-${idx}`}
                      label={`Dado ${idx + 1} (${slot.rotulo})`}
                      description={`1 a ${slot.lados}`}
                      value={editValoresDados[idx] ?? 1}
                      onChange={(v) => {
                        const valor = typeof v === 'number' ? v : Number(v) || 0
                        setEditValoresDados((atuais) => {
                          const proximos = [...atuais]
                          proximos[idx] = valor
                          return proximos
                        })
                      }}
                      allowDecimal={false}
                      clampBehavior="none"
                      w={115}
                    />
                  ))}
                </Group>
              )}
              <Checkbox
                label="Momento especial"
                checked={editMomentoEspecial}
                onChange={(e) => setEditMomentoEspecial(e.currentTarget.checked)}
              />
              {erroEdicao && (
                <Text c="vermelhao" size="sm">
                  {erroEdicao}
                </Text>
              )}
              <Group justify="flex-end">
                <Button variant="default" onClick={() => setEditando(null)}>
                  Cancelar
                </Button>
                <Button type="submit" loading={salvandoEdicao}>
                  Salvar
                </Button>
              </Group>
            </Stack>
          </form>
        )}
      </Modal>
    </div>
  )
}
