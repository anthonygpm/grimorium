import {
  Badge,
  Button,
  Card,
  Checkbox,
  Group,
  Loader,
  NumberInput,
  Paper,
  Select,
  Stack,
  Text,
  TextInput,
  Title,
} from '@mantine/core'
import { useState, type FormEvent } from 'react'

import {
  api,
  ErroApi,
  type EncontroEstado,
  type EstadoFicha,
  type Papel,
} from '../api.ts'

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
  const [nomeEncontro, setNomeEncontro] = useState('')
  const [fichaIdSelecionada, setFichaIdSelecionada] = useState<string | null>(null)
  const [nomeCombatente, setNomeCombatente] = useState('')
  const [npc, setNpc] = useState(false)
  const [rolarIniciativa, setRolarIniciativa] = useState(true)
  const [iniciativaManual, setIniciativaManual] = useState<number | string>(10)
  const [bonusManual, setBonusManual] = useState<number | string>('')
  const [manterOrdemManual, setManterOrdemManual] = useState(false)

  const [ocupado, setOcupado] = useState(false)
  const [erro, setErro] = useState<string | null>(null)

  const ehMestre = meuPapel === 'MESTRE'
  const encontro = encontroEstado.ativo ? encontroEstado.encontro : null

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

  return (
    <Card withBorder shadow="sm" padding="lg">
      <Stack gap="md">
        <Group justify="space-between" align="center">
          <Title order={4}>Iniciativa e turno atual</Title>
          {encontro && (
            <Badge color="violet" variant="filled">
              Rodada {encontro.rodada}
            </Badge>
          )}
        </Group>

        {erro && (
          <Text c="red" size="sm">
            {erro}
          </Text>
        )}

        {carregando ? (
          <Loader size="sm" />
        ) : !encontro ? (
          ehMestre ? (
            <form onSubmit={enviarInicio}>
              <Group align="flex-end" gap="sm">
                <TextInput
                  label="Nome do encontro"
                  placeholder="Ex.: Emboscada na estrada (opcional)"
                  value={nomeEncontro}
                  onChange={(e) => setNomeEncontro(e.currentTarget.value)}
                  maxLength={80}
                  style={{ flex: 1 }}
                />
                <Button type="submit" loading={ocupado}>
                  Iniciar encontro
                </Button>
              </Group>
            </form>
          ) : (
            <Text c="dimmed" size="sm">
              Nenhum encontro ativo no momento.
            </Text>
          )
        ) : (
          <Stack gap="md">
            <Group justify="space-between" align="center" wrap="wrap">
              <Text fw={600}>{encontro.nome}</Text>
              {ehMestre && (
                <Group gap="xs" wrap="wrap">
                  <Button
                    size="xs"
                    variant="light"
                    disabled={ocupado || encontro.combatentes.length === 0}
                    onClick={() => void executar(() => api.voltarTurno(mesaId))}
                  >
                    ← Turno anterior
                  </Button>
                  <Button
                    size="xs"
                    disabled={ocupado || encontro.combatentes.length === 0}
                    onClick={() => void executar(() => api.avancarTurno(mesaId))}
                  >
                    Próximo turno →
                  </Button>
                  <Button
                    size="xs"
                    variant="default"
                    disabled={ocupado || encontro.combatentes.length < 2}
                    onClick={() => void executar(() => api.ordenarEncontroPorIniciativa(mesaId))}
                  >
                    Ordenar por iniciativa
                  </Button>
                  <Button
                    size="xs"
                    color="red"
                    variant="light"
                    disabled={ocupado}
                    onClick={() => void executar(() => api.encerrarEncontro(mesaId))}
                  >
                    Encerrar encontro
                  </Button>
                </Group>
              )}
            </Group>

            {encontro.combatentes.length === 0 ? (
              <Text c="dimmed" size="sm">
                Nenhum combatente adicionado ainda.
              </Text>
            ) : (
              <Stack gap="xs">
                {encontro.combatentes.map((combatente, indice) => (
                  <Paper
                    key={combatente.id}
                    withBorder
                    p="sm"
                    style={
                      combatente.turnoAtual
                        ? { borderColor: 'var(--mantine-color-violet-5)', borderWidth: 2 }
                        : undefined
                    }
                  >
                    <Group justify="space-between" align="center" wrap="wrap">
                      <Group gap="xs">
                        <Badge color={combatente.turnoAtual ? 'violet' : 'gray'} variant="light">
                          Inic. {combatente.iniciativa}
                        </Badge>
                        <Text fw={combatente.turnoAtual ? 700 : 500}>{combatente.nome}</Text>
                        <Badge size="xs" variant="outline" color={combatente.npc ? 'orange' : 'blue'}>
                          {combatente.npc ? 'NPC' : 'Jogador'}
                        </Badge>
                        {combatente.turnoAtual && (
                          <Badge size="xs" color="violet">
                            Turno atual
                          </Badge>
                        )}
                      </Group>

                      {ehMestre && (
                        <Group gap="xs">
                          <Button
                            size="xs"
                            variant="subtle"
                            disabled={ocupado || indice === 0}
                            onClick={() => moverCombatente(indice, -1)}
                          >
                            ↑
                          </Button>
                          <Button
                            size="xs"
                            variant="subtle"
                            disabled={ocupado || indice === encontro.combatentes.length - 1}
                            onClick={() => moverCombatente(indice, 1)}
                          >
                            ↓
                          </Button>
                          <Button
                            size="xs"
                            color="red"
                            variant="subtle"
                            disabled={ocupado}
                            onClick={() => void executar(() => api.removerCombatente(mesaId, combatente.id))}
                          >
                            Remover
                          </Button>
                        </Group>
                      )}
                    </Group>
                  </Paper>
                ))}
              </Stack>
            )}

            {ehMestre && (
              <Paper withBorder p="sm">
                <form onSubmit={enviarCombatente}>
                  <Stack gap="xs">
                    <Text fw={500} size="sm">
                      Adicionar combatente
                    </Text>
                    <Group align="flex-end" gap="sm" wrap="wrap">
                      {opcoesFichas.length > 0 && (
                        <Select
                          label="Ficha da mesa (opcional)"
                          placeholder="Selecionar ficha"
                          clearable
                          data={opcoesFichas}
                          value={fichaIdSelecionada}
                          onChange={aoSelecionarFicha}
                          style={{ minWidth: 200 }}
                        />
                      )}
                      <TextInput
                        label="Nome"
                        placeholder="Nome do personagem ou NPC"
                        value={nomeCombatente}
                        onChange={(e) => setNomeCombatente(e.currentTarget.value)}
                        maxLength={80}
                        style={{ flex: 1, minWidth: 180 }}
                      />
                      {!rolarIniciativa ? (
                        <NumberInput
                          label="Iniciativa"
                          value={iniciativaManual}
                          onChange={setIniciativaManual}
                          min={-1000}
                          max={10000}
                          step={1}
                          w={110}
                        />
                      ) : (
                        !fichaIdSelecionada && (
                          <NumberInput
                            label="Bônus (opc.)"
                            placeholder="0"
                            value={bonusManual}
                            onChange={setBonusManual}
                            min={-1000}
                            max={1000}
                            step={1}
                            w={120}
                          />
                        )
                      )}
                    </Group>

                    <Group justify="space-between" align="center" wrap="wrap">
                      <Group gap="md" wrap="wrap">
                        <Checkbox
                          label="NPC"
                          checked={npc}
                          onChange={(e) => setNpc(e.currentTarget.checked)}
                        />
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
                      <Button type="submit" size="xs" loading={ocupado}>
                        Adicionar combatente
                      </Button>
                    </Group>
                  </Stack>
                </form>
              </Paper>
            )}
          </Stack>
        )}
      </Stack>
    </Card>
  )
}
