import {
  Badge,
  Button,
  Card,
  Checkbox,
  Group,
  Loader,
  Modal,
  NumberInput,
  Paper,
  SegmentedControl,
  Select,
  Stack,
  Tabs,
  Text,
  TextInput,
  Title,
} from '@mantine/core'
import { useMemo, useState, type FormEvent } from 'react'

import {
  api,
  ErroApi,
  type EstadoFicha,
  type GrupoDadosRolados,
  type ModoRolagem,
  type Papel,
  type Rolagem,
} from '../api.ts'

interface Props {
  mesaId: string
  usuarioId: string
  meuPapel: Papel
  estados: EstadoFicha[]
  rolagens: Rolagem[]
  carregando: boolean
  aoRegistrarRolagem: (rolagem: Rolagem) => void
  aoAtualizarRolagem: (rolagem: Rolagem) => void
  aoRemoverRolagem: (rolagemId: string) => void
}

const CAMPOS_DND5E = [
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

function formatarGrupo(grupo: GrupoDadosRolados, modo: ModoRolagem, indice: number): string {
  const prefixo = indice === 0 ? (grupo.sinal < 0 ? '-' : '') : grupo.sinal < 0 ? '-' : '+'
  if (modo !== 'NORMAL' && grupo.valores.length === 2 && grupo.escolhidos.length === 1) {
    const escolhido = grupo.escolhidos[0]
    const outro = grupo.valores[0] === escolhido ? grupo.valores[1] : grupo.valores[0]
    return `${prefixo}d${grupo.lados}: [${escolhido}, ~${outro}~]`
  }
  return `${prefixo}${grupo.valores.length}d${grupo.lados}: [${grupo.valores.join(', ')}]`
}

function formatarDetalhes(rolagem: Rolagem): string {
  const partes = rolagem.dadosRolados.map((g, idx) => formatarGrupo(g, rolagem.modo, idx))
  if (rolagem.modificador > 0) {
    partes.push(`+${rolagem.modificador}`)
  } else if (rolagem.modificador < 0) {
    partes.push(`${rolagem.modificador}`)
  }
  return partes.join(' ')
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
  carregando,
  aoRegistrarRolagem,
  aoAtualizarRolagem,
  aoRemoverRolagem,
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
  const [erro, setErro] = useState<string | null>(null)

  const fichaAtivaId =
    fichaId && fichasEditaveis.some((f) => f.fichaId === fichaId)
      ? fichaId
      : (fichasEditaveis[0]?.fichaId ?? null)

  const ttsTipoEfetivo = ttsOrigemTipo === 'campo' && fichaAtivaId ? 'campo' : 'expressao'
  const ttsSlots = useMemo(() => {
    if (ttsTipoEfetivo === 'campo') {
      return ttsModo === 'NORMAL' ? [{ lados: 20, rotulo: 'd20' }] : [
        { lados: 20, rotulo: 'd20' },
        { lados: 20, rotulo: 'd20' },
      ]
    }
    return extrairDadosEsperados(ttsExpressao, ttsModo)
  }, [ttsTipoEfetivo, ttsModo, ttsExpressao])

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
              chave: ttsChaveCampo,
              modo: ttsModo,
              bonusExtra: ttsBonusExtra,
              valoresDados: valores,
              rotulo: ttsRotulo.trim() || null,
              momentoEspecial: ttsMomentoEspecial,
              secreta: meuPapel === 'MESTRE' && ttsSecreta,
            }
          : {
              expressao: ttsExpressao.trim(),
              modo: ttsModo,
              valoresDados: valores,
              rotulo: ttsRotulo.trim() || null,
              momentoEspecial: ttsMomentoEspecial,
              secreta: meuPapel === 'MESTRE' && ttsSecreta,
            },
      )
      aoRegistrarRolagem(nova)
      setTtsMomentoEspecial(false)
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

  async function enviarExpressao(e: FormEvent) {
    e.preventDefault()
    if (!expressao.trim()) {
      return
    }
    setErro(null)
    setRolando(true)
    try {
      const nova = await api.rolarExpressao(mesaId, {
        expressao: expressao.trim(),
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
        chave: chaveCampo,
        modo: modoCampo,
        bonusExtra,
        secreta: meuPapel === 'MESTRE' && secretaCampo,
      })
      aoRegistrarRolagem(nova)
    } catch (err) {
      setErro(err instanceof ErroApi ? err.message : 'Não foi possível rolar o campo da ficha.')
    } finally {
      setRolando(false)
    }
  }

  return (
    <Card withBorder shadow="sm" padding="lg">
      <Stack gap="md">
        <Title order={4}>Rolagens e histórico da mesa</Title>

        <Tabs defaultValue="expressao">
          <Tabs.List>
            <Tabs.Tab value="expressao">Expressão</Tabs.Tab>
            <Tabs.Tab value="campo">Campo da ficha</Tabs.Tab>
            <Tabs.Tab value="tts">Registrar rolagem do TTS</Tabs.Tab>
          </Tabs.List>

          <Tabs.Panel value="expressao" pt="sm">
            <form onSubmit={enviarExpressao}>
              <Stack gap="sm">
                <Group align="flex-end" wrap="wrap">
                  <TextInput
                    label="Expressão"
                    placeholder="Ex.: 1d20+5, 2d6"
                    value={expressao}
                    onChange={(e) => setExpressao(e.currentTarget.value)}
                    style={{ flex: 1, minWidth: 160 }}
                  />
                  <TextInput
                    label="Rótulo (opcional)"
                    placeholder="Ex.: Ataque com espada"
                    value={rotuloExpressao}
                    onChange={(e) => setRotuloExpressao(e.currentTarget.value)}
                    style={{ flex: 1, minWidth: 180 }}
                  />
                  <Button type="submit" loading={rolando} disabled={!expressao.trim()}>
                    Rolar
                  </Button>
                </Group>

                <Group justify="space-between" align="center" wrap="wrap">
                  <SegmentedControl
                    size="xs"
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
                </Group>
              </Stack>
            </form>
          </Tabs.Panel>

          <Tabs.Panel value="campo" pt="sm">
            {fichasEditaveis.length === 0 ? (
              <Text c="dimmed" size="sm">
                Adicione uma ficha no painel acima para rolar atributos ou perícias.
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
                      data={CAMPOS_DND5E}
                      value={chaveCampo}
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
                      Rolar d20
                    </Button>
                  </Group>

                  <Group justify="space-between" align="center" wrap="wrap">
                    <SegmentedControl
                      size="xs"
                      data={OPCOES_MODO}
                      value={modoCampo}
                      onChange={(v) => setModoCampo(v as ModoRolagem)}
                    />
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
                  <SegmentedControl
                    size="xs"
                    data={OPCOES_MODO}
                    value={ttsModo}
                    onChange={(v) => setTtsModo(v as ModoRolagem)}
                  />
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
                      data={CAMPOS_DND5E}
                      value={ttsChaveCampo}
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
          <Text c="red" size="sm">
            {erro}
          </Text>
        )}

        {carregando ? (
          <Group justify="center" py="md">
            <Loader size="sm" />
          </Group>
        ) : rolagens.length === 0 ? (
          <Text c="dimmed" size="sm">
            Nenhuma rolagem registrada nesta mesa ainda.
          </Text>
        ) : (
          <Stack gap="xs">
            {rolagens.map((rolagem) => (
              <Paper
                key={rolagem.id}
                withBorder
                p="sm"
                style={rolagem.momentoEspecial ? { borderColor: 'var(--mantine-color-yellow-5)' } : undefined}
              >
                <Group justify="space-between" align="center" wrap="nowrap">
                  <Stack gap={2}>
                    <Group gap="xs" wrap="wrap">
                      <Text fw={600} size="sm">
                        {rolagem.autorNome}
                      </Text>
                      {rolagem.rotulo && (
                        <Text size="sm" c="dimmed">
                          • {rolagem.rotulo}
                        </Text>
                      )}
                      {rolagem.origem === 'TTS' && (
                        <Badge size="xs" color="cyan" variant="light">
                          TTS
                        </Badge>
                      )}
                      {rolagem.momentoEspecial && (
                        <Badge size="xs" color="yellow" variant="filled">
                          Momento especial
                        </Badge>
                      )}
                      {rolagem.modo !== 'NORMAL' && (
                        <Badge size="xs" variant="light" color={rolagem.modo === 'VANTAGEM' ? 'teal' : 'orange'}>
                          {ROTULO_MODO[rolagem.modo]}
                        </Badge>
                      )}
                      {rolagem.secreta && (
                        <Badge size="xs" color="grape">
                          Secreta
                        </Badge>
                      )}
                    </Group>
                    <Text size="xs" c="dimmed">
                      {rolagem.expressao} → {formatarDetalhes(rolagem)}
                    </Text>
                  </Stack>

                  <Group gap="xs" wrap="nowrap">
                    {meuPapel === 'MESTRE' && (
                      <>
                        <Button size="xs" variant="subtle" onClick={() => abrirEdicao(rolagem)}>
                          Editar
                        </Button>
                        <Button
                          size="xs"
                          color="red"
                          variant="subtle"
                          loading={removendoId === rolagem.id}
                          onClick={() => remover(rolagem.id)}
                        >
                          Remover
                        </Button>
                      </>
                    )}
                    <Badge size="xl" variant="filled" color={rolagem.secreta ? 'grape' : 'violet'}>
                      {rolagem.total}
                    </Badge>
                  </Group>
                </Group>
              </Paper>
            ))}
          </Stack>
        )}
      </Stack>

      <Modal opened={editando !== null} onClose={() => setEditando(null)} title="Editar rolagem">
        {editando && (
          <form onSubmit={salvarEdicao}>
            <Stack gap="sm">
              <Text size="xs" c="dimmed">
                {editando.autorNome} • {editando.expressao}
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
                <Text c="red" size="sm">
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
    </Card>
  )
}
