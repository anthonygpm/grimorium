import {
  Badge,
  Button,
  Card,
  Checkbox,
  Group,
  Loader,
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
import { useState, type FormEvent } from 'react'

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

export function PainelRolagens({
  mesaId,
  usuarioId,
  meuPapel,
  estados,
  rolagens,
  carregando,
  aoRegistrarRolagem,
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

  const [rolando, setRolando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)

  const fichaAtivaId =
    fichaId && fichasEditaveis.some((f) => f.fichaId === fichaId)
      ? fichaId
      : (fichasEditaveis[0]?.fichaId ?? null)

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
              <Paper key={rolagem.id} withBorder p="sm">
                <Group justify="space-between" align="center" wrap="nowrap">
                  <Stack gap={2}>
                    <Group gap="xs">
                      <Text fw={600} size="sm">
                        {rolagem.autorNome}
                      </Text>
                      {rolagem.rotulo && (
                        <Text size="sm" c="dimmed">
                          • {rolagem.rotulo}
                        </Text>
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

                  <Badge size="xl" variant="filled" color={rolagem.secreta ? 'grape' : 'violet'}>
                    {rolagem.total}
                  </Badge>
                </Group>
              </Paper>
            ))}
          </Stack>
        )}
      </Stack>
    </Card>
  )
}
