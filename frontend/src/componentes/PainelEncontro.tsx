import { ActionIcon, Button, Checkbox, Group, Loader, Menu, NumberInput, Select, Text, TextInput } from '@mantine/core'
import { useReducedMotion } from '@mantine/hooks'
import { IconArrowBackUp, IconDots, IconPlus, IconX } from '@tabler/icons-react'
import { useEffect, useRef, useState, type FormEvent } from 'react'

import {
  api,
  ErroApi,
  type EncontroEstado,
  type EstadoFicha,
  type Papel,
  urlDaFoto,
} from '../api.ts'
import { Capitular } from './Capitular.tsx'

interface Props {
  mesaId: string
  meuPapel: Papel
  estados: EstadoFicha[]
  encontroEstado: EncontroEstado
  carregando: boolean
  aoAtualizarEncontro: (estado: EncontroEstado) => void
}

export function PainelEncontro({
  mesaId,
  meuPapel,
  estados,
  encontroEstado,
  carregando,
  aoAtualizarEncontro,
}: Props) {
  const fotoDoCombatente = (fichaId: string | null) => {
    const estado = fichaId ? estados.find((e) => e.fichaId === fichaId) : undefined
    return estado ? urlDaFoto(mesaId, estado.fichaId, estado.fotoVersao) : null
  }
  const [nomeEncontro, setNomeEncontro] = useState('')
  const [fichaIdSelecionada, setFichaIdSelecionada] = useState<string | null>(null)
  const [nomeCombatente, setNomeCombatente] = useState('')
  const [npc, setNpc] = useState(false)
  const [rolarIniciativa, setRolarIniciativa] = useState(true)
  const [iniciativaManual, setIniciativaManual] = useState<number | string>(10)
  const [bonusManual, setBonusManual] = useState<number | string>('')
  const [manterOrdemManual, setManterOrdemManual] = useState(false)

  const [adicionando, setAdicionando] = useState(false)
  const [ocupado, setOcupado] = useState(false)
  const [erro, setErro] = useState<string | null>(null)

  const ehMestre = meuPapel === 'MESTRE'
  const encontro = encontroEstado.ativo ? encontroEstado.encontro : null

  // A fila acompanha a vez: quem joga agora fica sempre à vista.
  const fila = useRef<HTMLOListElement>(null)
  const semMovimento = useReducedMotion()
  const daVezId = encontro?.combatentes.find((c) => c.turnoAtual)?.id
  useEffect(() => {
    const lista = fila.current
    const item = lista?.querySelector<HTMLElement>('[aria-current]')
    if (lista && item && daVezId) {
      const left = item.offsetLeft - lista.offsetLeft - lista.clientWidth / 3
      lista.scrollTo({ left, behavior: semMovimento ? 'auto' : 'smooth' })
    }
  }, [daVezId, semMovimento])

  async function executar(acao: () => Promise<EncontroEstado>, aoSucesso?: () => void) {
    setErro(null)
    setOcupado(true)
    try {
      const atualizado = await acao()
      aoAtualizarEncontro(atualizado)
      aoSucesso?.()
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível atualizar o encontro.')
    } finally {
      setOcupado(false)
    }
  }

  function aoSelecionarFicha(fichaId: string | null) {
    setFichaIdSelecionada(fichaId)
    if (!fichaId) {
      return
    }
    const ficha = estados.find((item) => item.fichaId === fichaId)
    if (ficha) {
      setNomeCombatente(ficha.nomePersonagem)
      setNpc(ficha.donoId === null)
    }
  }

  function enviarInicio(e: FormEvent) {
    e.preventDefault()
    const nome = nomeEncontro.trim()
    void executar(
      () => api.iniciarEncontro(mesaId, nome ? { nome } : {}),
      () => setNomeEncontro(''),
    )
  }

  function enviarCombatente(e: FormEvent) {
    e.preventDefault()
    const nome = nomeCombatente.trim()
    if (!nome && !fichaIdSelecionada) {
      setErro('Informe o nome do combatente ou selecione uma ficha.')
      return
    }

    const iniciativaNumero =
      typeof iniciativaManual === 'number' ? iniciativaManual : Number(iniciativaManual)
    if (!rolarIniciativa && !Number.isFinite(iniciativaNumero)) {
      setErro('Informe um valor numérico para a iniciativa.')
      return
    }

    const bonusNumero =
      typeof bonusManual === 'number'
        ? bonusManual
        : bonusManual === ''
          ? null
          : Number(bonusManual)

    void executar(
      () =>
        api.adicionarCombatente(mesaId, {
          fichaId: fichaIdSelecionada,
          nome: nome || undefined,
          npc,
          rolarIniciativa,
          iniciativa: rolarIniciativa ? null : Math.trunc(iniciativaNumero),
          bonusIniciativa:
            rolarIniciativa && bonusNumero !== null && Number.isFinite(bonusNumero)
              ? Math.trunc(bonusNumero)
              : null,
          manterOrdemManual,
        }),
      () => {
        setFichaIdSelecionada(null)
        setNomeCombatente('')
        setNpc(false)
        setBonusManual('')
      },
    )
  }

  function moverCombatente(indiceAtual: number, direcao: -1 | 1) {
    if (!encontro) {
      return
    }
    const indiceDestino = indiceAtual + direcao
    if (indiceDestino < 0 || indiceDestino >= encontro.combatentes.length) {
      return
    }
    const ids = encontro.combatentes.map((c) => c.id)
    const [movido] = ids.splice(indiceAtual, 1)
    ids.splice(indiceDestino, 0, movido)
    void executar(() => api.reordenarEncontro(mesaId, ids))
  }

  const opcoesFichas = estados.map((item) => ({
    value: item.fichaId,
    label: item.donoId ? item.nomePersonagem : `${item.nomePersonagem} (NPC)`,
  }))

  if (carregando) {
    return (
      <div className="fita">
        <Loader size="sm" />
      </div>
    )
  }

  const avisoDeErro = erro && (
    <Text c="vermelhao" size="sm" role="alert" className="fita-erro">
      {erro}
    </Text>
  )

  if (!encontro) {
    return (
      <div className="fita" data-parada>
        {ehMestre ? (
          <form onSubmit={enviarInicio} className="fita-inicio">
            <TextInput
              label="Nome do encontro"
              placeholder="Ex.: Emboscada na estrada (opcional)"
              value={nomeEncontro}
              onChange={(e) => setNomeEncontro(e.currentTarget.value)}
              maxLength={80}
            />
            <Button type="submit" loading={ocupado}>
              Iniciar encontro
            </Button>
          </form>
        ) : (
          <p>Nenhum encontro ativo no momento.</p>
        )}
        {avisoDeErro}
      </div>
    )
  }

  const semCombatentes = encontro.combatentes.length === 0

  return (
    <div className="fita">
      <div className="fita-rodada">
        <h2>{encontro.nome}</h2>
        <p className="fita-numero">Rodada {encontro.rodada}</p>
        {ehMestre && (
          <div className="fita-turno">
            <Button disabled={ocupado || semCombatentes} onClick={() => void executar(() => api.avancarTurno(mesaId))}>
              Próximo turno
            </Button>
            <ActionIcon
              size={36}
              variant="default"
              aria-label="Turno anterior"
              title="Turno anterior"
              disabled={ocupado || semCombatentes}
              onClick={() => void executar(() => api.voltarTurno(mesaId))}
            >
              <IconArrowBackUp size={20} aria-hidden />
            </ActionIcon>
            <Menu position="bottom-start" withinPortal>
              <Menu.Target>
                <ActionIcon size={36} variant="default" aria-label="Mais ações do encontro" title="Mais ações">
                  <IconDots size={20} aria-hidden />
                </ActionIcon>
              </Menu.Target>
              <Menu.Dropdown>
                <Menu.Item
                  disabled={ocupado || encontro.combatentes.length < 2}
                  onClick={() => void executar(() => api.ordenarEncontroPorIniciativa(mesaId))}
                >
                  Ordenar por iniciativa
                </Menu.Item>
                <Menu.Item
                  color="vermelhao"
                  disabled={ocupado}
                  onClick={() => void executar(() => api.encerrarEncontro(mesaId))}
                >
                  Encerrar encontro
                </Menu.Item>
              </Menu.Dropdown>
            </Menu>
          </div>
        )}
      </div>

      <ol className="fila" ref={fila} aria-label="Ordem de iniciativa">
        {encontro.combatentes.map((combatente, indice) => {
          const conteudo = (
            <>
              <span className="combatente-retrato">
                <Capitular
                  nome={combatente.nome}
                  tinta={combatente.npc ? 'carvao' : undefined}
                  foto={fotoDoCombatente(combatente.fichaId)}
                />
                <span className="combatente-iniciativa">
                  <span className="visually-hidden">Iniciativa </span>
                  {combatente.iniciativa}
                </span>
              </span>
              <span className="combatente-nome">{combatente.nome}</span>
              <span className="combatente-tipo">
                {combatente.turnoAtual ? 'Turno atual' : combatente.npc ? 'NPC' : 'Jogador'}
              </span>
            </>
          )
          return (
            <li key={combatente.id} className="combatente" aria-current={combatente.turnoAtual ? 'true' : undefined}>
              {ehMestre ? (
                <Menu position="bottom" withinPortal>
                  <Menu.Target>
                    <button type="button" className="combatente-corpo" title="Mover ou remover">
                      {conteudo}
                    </button>
                  </Menu.Target>
                  <Menu.Dropdown>
                    <Menu.Item disabled={ocupado || indice === 0} onClick={() => moverCombatente(indice, -1)}>
                      Mover para antes
                    </Menu.Item>
                    <Menu.Item
                      disabled={ocupado || indice === encontro.combatentes.length - 1}
                      onClick={() => moverCombatente(indice, 1)}
                    >
                      Mover para depois
                    </Menu.Item>
                    <Menu.Item
                      color="vermelhao"
                      disabled={ocupado}
                      onClick={() => void executar(() => api.removerCombatente(mesaId, combatente.id))}
                    >
                      Remover
                    </Menu.Item>
                  </Menu.Dropdown>
                </Menu>
              ) : (
                <div className="combatente-corpo">{conteudo}</div>
              )}
            </li>
          )
        })}
        {semCombatentes && !ehMestre && <li className="apagado">Nenhum combatente adicionado ainda.</li>}
        {ehMestre && (
          <li className="combatente combatente-novo">
            <button
              type="button"
              className="combatente-corpo"
              aria-expanded={adicionando}
              onClick={() => setAdicionando((aberto) => !aberto)}
            >
              <span className="combatente-retrato">
                {adicionando ? <IconX size={26} aria-hidden /> : <IconPlus size={26} aria-hidden />}
              </span>
              <span className="combatente-nome">{adicionando ? 'Fechar' : 'Adicionar combatente'}</span>
            </button>
          </li>
        )}
      </ol>

      {avisoDeErro}

      {ehMestre && adicionando && (
        <form onSubmit={enviarCombatente} className="fita-adicionar" aria-label="Adicionar combatente">
          <div className="campos">
            {opcoesFichas.length > 0 && (
              <Select
                label="Ficha da mesa (opcional)"
                placeholder="Selecionar ficha"
                clearable
                data={opcoesFichas}
                value={fichaIdSelecionada}
                onChange={aoSelecionarFicha}
              />
            )}
            <TextInput
              label="Nome"
              placeholder="Nome do personagem ou NPC"
              value={nomeCombatente}
              onChange={(e) => setNomeCombatente(e.currentTarget.value)}
              maxLength={80}
            />
            {!rolarIniciativa ? (
              <NumberInput
                label="Iniciativa"
                value={iniciativaManual}
                onChange={setIniciativaManual}
                min={-1000}
                max={10000}
                step={1}
              />
            ) : (
              !fichaIdSelecionada && (
                <NumberInput
                  label="Bônus (opcional)"
                  placeholder="0"
                  value={bonusManual}
                  onChange={setBonusManual}
                  min={-1000}
                  max={1000}
                  step={1}
                />
              )
            )}
          </div>
          <div className="rodape-do-form">
            <Group gap="md">
              <Checkbox label="NPC" checked={npc} onChange={(e) => setNpc(e.currentTarget.checked)} />
              <Checkbox
                label="Rolar iniciativa (1d20 + bônus)"
                checked={rolarIniciativa}
                onChange={(e) => setRolarIniciativa(e.currentTarget.checked)}
              />
              <Checkbox
                label="Manter no fim da fila"
                checked={manterOrdemManual}
                onChange={(e) => setManterOrdemManual(e.currentTarget.checked)}
              />
            </Group>
            <Button type="submit" loading={ocupado}>
              Adicionar combatente
            </Button>
          </div>
        </form>
      )}
    </div>
  )
}
