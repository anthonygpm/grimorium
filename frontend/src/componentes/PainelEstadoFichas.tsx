import {
  Badge,
  Button,
  Card,
  Checkbox,
  Group,
  Loader,
  NumberInput,
  Paper,
  Progress,
  Stack,
  Text,
  TextInput,
  Title,
} from '@mantine/core'
import { useState, type FormEvent } from 'react'

import { api, ErroApi, type EstadoFicha, type Papel, type Participante } from '../api.ts'
import { ModalHistoricoFicha } from './ModalHistoricoFicha.tsx'

interface Props {
  mesaId: string
  usuarioId: string
  meuPapel: Papel
  participantes: Participante[]
  estados: EstadoFicha[]
  carregando: boolean
  aoAtualizarEstado: (estado: EstadoFicha) => void
}

function corBarraPv(atual: number, maximo: number): string {
  if (maximo <= 0) {
    return 'gray'
  }
  const fracao = atual / maximo
  if (fracao > 0.5) {
    return 'green'
  }
  if (fracao > 0.25) {
    return 'yellow'
  }
  return 'red'
}

function rotuloRecurso(chave: string): string {
  return chave.replaceAll('_', ' ')
}

export function PainelEstadoFichas({
  mesaId,
  usuarioId,
  meuPapel,
  participantes,
  estados,
  carregando,
  aoAtualizarEstado,
}: Props) {
  const [nomeNovo, setNomeNovo] = useState('')
  const [npc, setNpc] = useState(false)
  const [criando, setCriando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [historicoAlvo, setHistoricoAlvo] = useState<{ fichaId: string; nome: string } | null>(null)

  async function criarFicha(e: FormEvent) {
    e.preventDefault()
    const nome = nomeNovo.trim()
    if (!nome) {
      return
    }
    setErro(null)
    setCriando(true)
    try {
      const criado = await api.criarEstadoFicha(mesaId, {
        nomePersonagem: nome,
        donoId: meuPapel === 'MESTRE' && npc ? null : usuarioId,
      })
      aoAtualizarEstado(criado)
      setNomeNovo('')
      setNpc(false)
    } catch (err) {
      setErro(err instanceof ErroApi ? err.message : 'Não foi possível adicionar a ficha.')
    } finally {
      setCriando(false)
    }
  }

  return (
    <Card withBorder shadow="sm" padding="lg">
      <Stack gap="md">
        <Title order={4}>PV e recursos ao vivo</Title>

        <form onSubmit={criarFicha}>
          <Stack gap="xs">
            <Group align="flex-end" wrap="wrap">
              <TextInput
                label="Adicionar personagem à sessão"
                placeholder="Nome do personagem"
                value={nomeNovo}
                onChange={(e) => setNomeNovo(e.currentTarget.value)}
                style={{ flex: 1, minWidth: 200 }}
              />
              <Button type="submit" loading={criando} disabled={!nomeNovo.trim()}>
                Adicionar
              </Button>
            </Group>
            {meuPapel === 'MESTRE' && (
              <Checkbox
                label="Ficha de NPC (controlada só pelo mestre)"
                checked={npc}
                onChange={(e) => setNpc(e.currentTarget.checked)}
              />
            )}
          </Stack>
        </form>

        {erro && (
          <Text c="red" size="sm">
            {erro}
          </Text>
        )}

        {carregando ? (
          <Group justify="center" py="md">
            <Loader size="sm" />
          </Group>
        ) : estados.length === 0 ? (
          <Text c="dimmed" size="sm">
            Nenhum personagem adicionado ao controle ao vivo ainda.
          </Text>
        ) : (
          <Stack gap="sm">
            {estados.map((estado) => (
              <CartaoEstadoFicha
                key={estado.fichaId}
                mesaId={mesaId}
                usuarioId={usuarioId}
                meuPapel={meuPapel}
                participantes={participantes}
                estado={estado}
                aoAtualizar={aoAtualizarEstado}
                aoAbrirHistorico={() =>
                  setHistoricoAlvo({ fichaId: estado.fichaId, nome: estado.nomePersonagem })
                }
              />
            ))}
          </Stack>
        )}
      </Stack>

      <ModalHistoricoFicha
        mesaId={mesaId}
        fichaId={historicoAlvo?.fichaId ?? null}
        nomePersonagem={historicoAlvo?.nome ?? ''}
        aoFechar={() => setHistoricoAlvo(null)}
      />
    </Card>
  )
}

interface CartaoProps {
  mesaId: string
  usuarioId: string
  meuPapel: Papel
  participantes: Participante[]
  estado: EstadoFicha
  aoAtualizar: (estado: EstadoFicha) => void
  aoAbrirHistorico: () => void
}

function CartaoEstadoFicha({
  mesaId,
  usuarioId,
  meuPapel,
  participantes,
  estado,
  aoAtualizar,
  aoAbrirHistorico,
}: CartaoProps) {
  const [quantia, setQuantia] = useState(1)
  const [pvTemp, setPvTemp] = useState(estado.pvTemporario)
  const [ocupado, setOcupado] = useState(false)
  const [erro, setErro] = useState<string | null>(null)

  const podeEditar = meuPapel === 'MESTRE' || estado.donoId === usuarioId
  const nomeDono =
    estado.donoId === null
      ? 'NPC'
      : estado.donoId === usuarioId
        ? 'Sua ficha'
        : participantes.find((p) => p.usuarioId === estado.donoId)?.nomeExibicao ?? 'Jogador'

  const percentual = Math.min(100, Math.round((estado.pvAtual / Math.max(1, estado.pvMaximo)) * 100))

  async function executar(acao: () => Promise<EstadoFicha>) {
    setErro(null)
    setOcupado(true)
    try {
      const atualizado = await acao()
      setPvTemp(atualizado.pvTemporario)
      aoAtualizar(atualizado)
    } catch (err) {
      setErro(err instanceof ErroApi ? err.message : 'Não foi possível atualizar o estado.')
    } finally {
      setOcupado(false)
    }
  }

  return (
    <Paper withBorder p="md">
      <Stack gap="sm">
        <Group justify="space-between" align="center">
          <Group gap="xs">
            <Text fw={600}>{estado.nomePersonagem}</Text>
            <Badge variant="light" color={estado.donoId === null ? 'gray' : 'violet'} size="sm">
              {nomeDono}
            </Badge>
          </Group>
          <Group gap="xs">
            <Text fw={600} size="sm">
              PV: {estado.pvAtual} / {estado.pvMaximo}
            </Text>
            {estado.pvTemporario > 0 && (
              <Badge color="cyan" variant="light" size="sm">
                +{estado.pvTemporario} temp
              </Badge>
            )}
            {meuPapel === 'MESTRE' && (
              <Button size="xs" variant="subtle" onClick={aoAbrirHistorico}>
                Histórico
              </Button>
            )}
          </Group>
        </Group>

        <Progress value={percentual} color={corBarraPv(estado.pvAtual, estado.pvMaximo)} size="lg" />

        {podeEditar && (
          <Group gap="sm" align="flex-end" wrap="wrap">
            <NumberInput
              label="Dano / Cura"
              min={1}
              value={quantia}
              onChange={(v) => setQuantia(Math.max(1, typeof v === 'number' ? v : Number(v) || 1))}
              w={105}
              size="xs"
            />
            <Button
              size="xs"
              color="red"
              loading={ocupado}
              onClick={() => executar(() => api.aplicarDano(mesaId, estado.fichaId, quantia))}
            >
              Dano
            </Button>
            <Button
              size="xs"
              color="green"
              variant="light"
              loading={ocupado}
              onClick={() => executar(() => api.aplicarCura(mesaId, estado.fichaId, quantia))}
            >
              Cura
            </Button>

            <NumberInput
              label="PV temporário"
              min={0}
              value={pvTemp}
              onChange={(v) => setPvTemp(Math.max(0, typeof v === 'number' ? v : Number(v) || 0))}
              w={110}
              size="xs"
            />
            <Button
              size="xs"
              variant="default"
              loading={ocupado}
              onClick={() => executar(() => api.definirPvTemporario(mesaId, estado.fichaId, pvTemp))}
            >
              Definir temp
            </Button>
          </Group>
        )}

        {estado.recursos.length > 0 && (
          <Stack gap="xs">
            {estado.recursos.map((recurso) => (
              <Group key={recurso.chave} justify="space-between" align="center">
                <Text size="sm" tt="capitalize">
                  {rotuloRecurso(recurso.chave)}: <strong>{recurso.disponivel}</strong> / {recurso.maximo}
                </Text>
                {podeEditar && (
                  <Group gap="xs">
                    <Button
                      size="xs"
                      variant="default"
                      disabled={ocupado || recurso.disponivel <= 0}
                      onClick={() =>
                        executar(() => api.alterarRecurso(mesaId, estado.fichaId, recurso.chave, recurso.gasto + 1))
                      }
                    >
                      Gastar (-1)
                    </Button>
                    <Button
                      size="xs"
                      variant="light"
                      disabled={ocupado || recurso.gasto <= 0}
                      onClick={() =>
                        executar(() => api.alterarRecurso(mesaId, estado.fichaId, recurso.chave, recurso.gasto - 1))
                      }
                    >
                      Recuperar (+1)
                    </Button>
                  </Group>
                )}
              </Group>
            ))}
          </Stack>
        )}

        {erro && (
          <Text c="red" size="xs">
            {erro}
          </Text>
        )}
      </Stack>
    </Paper>
  )
}
