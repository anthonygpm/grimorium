import {
  Alert,
  Badge,
  Button,
  Card,
  Center,
  Container,
  Group,
  Loader,
  Paper,
  Stack,
  Text,
  TextInput,
  Title,
} from '@mantine/core'
import { useCallback, useEffect, useState } from 'react'

import {
  api,
  ErroApi,
  rotuloSistema,
  type ConviteInfo,
  type EncontroEstado,
  type EstadoFicha,
  type MesaDetalhe,
  type Rolagem,
} from '../api.ts'
import { PainelEncontro } from '../componentes/PainelEncontro.tsx'
import { PainelEstadoFichas } from '../componentes/PainelEstadoFichas.tsx'
import { PainelFichas } from '../ficha/PainelFichas.tsx'
import { PainelRolagens } from '../componentes/PainelRolagens.tsx'
import { type EventoDaMesa, type StatusConexao } from '../ws/stomp.ts'
import { useMesaTempoReal } from '../ws/useMesaTempoReal.ts'

interface Props {
  mesaId: string
  usuarioId: string
  aoVoltar: () => void
  aoSerRemovido?: (mensagem: string) => void
}

const BADGE_CONEXAO: Record<StatusConexao, { cor: string; texto: string }> = {
  conectado: { cor: 'green', texto: 'Ao vivo' },
  conectando: { cor: 'gray', texto: 'Conectando...' },
  reconectando: { cor: 'yellow', texto: 'Reconectando...' },
  desconectado: { cor: 'red', texto: 'Offline' },
}

export function TelaMesa({ mesaId, usuarioId, aoVoltar, aoSerRemovido }: Props) {
  const [mesa, setMesa] = useState<MesaDetalhe | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState<string | null>(null)

  const [estados, setEstados] = useState<EstadoFicha[]>([])
  const [carregandoEstados, setCarregandoEstados] = useState(true)
  const [encontroEstado, setEncontroEstado] = useState<EncontroEstado>({ ativo: false, encontro: null })
  const [carregandoEncontro, setCarregandoEncontro] = useState(true)
  const [rolagens, setRolagens] = useState<Rolagem[]>([])
  const [carregandoRolagens, setCarregandoRolagens] = useState(true)

  const atualizarEstadoNaLista = useCallback((atualizado: EstadoFicha) => {
    setEstados((atuais) => {
      const existe = atuais.some((item) => item.fichaId === atualizado.fichaId)
      if (!existe) {
        return [...atuais, atualizado].sort((a, b) => a.nomePersonagem.localeCompare(b.nomePersonagem))
      }
      return atuais.map((item) => (item.fichaId === atualizado.fichaId ? atualizado : item))
    })
  }, [])

  const adicionarRolagemNoHistorico = useCallback((nova: Rolagem) => {
    setRolagens((atuais) => (atuais.some((item) => item.id === nova.id) ? atuais : [nova, ...atuais]))
  }, [])

  const atualizarRolagemNoHistorico = useCallback((atualizada: Rolagem) => {
    setRolagens((atuais) => atuais.map((item) => (item.id === atualizada.id ? atualizada : item)))
  }, [])

  const removerRolagemDoHistorico = useCallback((rolagemId: string) => {
    setRolagens((atuais) => atuais.filter((item) => item.id !== rolagemId))
  }, [])

  const aoReceberEvento = useCallback(
    (evento: EventoDaMesa) => {
      if (evento.tipo === 'ESTADO_FICHA_ATUALIZADO' && evento.dados) {
        atualizarEstadoNaLista(evento.dados as EstadoFicha)
        return
      }
      if (evento.tipo === 'ENCONTRO_ATUALIZADO' && evento.dados) {
        setEncontroEstado(evento.dados as EncontroEstado)
        return
      }
      if (evento.tipo === 'NOVA_ROLAGEM' && evento.dados) {
        adicionarRolagemNoHistorico(evento.dados as Rolagem)
        return
      }
      if (evento.tipo === 'ROLAGEM_ATUALIZADA' && evento.dados) {
        atualizarRolagemNoHistorico(evento.dados as Rolagem)
        return
      }
      if (evento.tipo === 'ROLAGEM_REMOVIDA' && evento.dados) {
        const dados = evento.dados as { id?: string }
        if (dados.id) {
          removerRolagemDoHistorico(dados.id)
        }
        return
      }
      if (evento.tipo === 'PARTICIPANTE_REMOVIDO') {
        const dados = evento.dados as { motivo?: string } | null
        const mensagem = dados?.motivo ?? 'Você foi removido desta mesa pelo mestre.'
        if (aoSerRemovido) {
          aoSerRemovido(mensagem)
        } else {
          aoVoltar()
        }
      }
    },
    [
      atualizarEstadoNaLista,
      adicionarRolagemNoHistorico,
      atualizarRolagemNoHistorico,
      removerRolagemDoHistorico,
      aoSerRemovido,
      aoVoltar,
    ],
  )

  const statusConexao = useMesaTempoReal(mesaId, aoReceberEvento)
  const seloConexao = BADGE_CONEXAO[statusConexao]

  const [convite, setConvite] = useState<ConviteInfo | null>(null)
  const [carregandoConvite, setCarregandoConvite] = useState(false)
  const [erroConvite, setErroConvite] = useState<string | null>(null)
  const [copiado, setCopiado] = useState(false)

  const [removendoId, setRemovendoId] = useState<string | null>(null)
  const [erroParticipante, setErroParticipante] = useState<string | null>(null)

  useEffect(() => {
    let ativo = true
    setCarregando(true)
    setCarregandoEstados(true)
    setCarregandoEncontro(true)
    setCarregandoRolagens(true)
    setErro(null)
    setConvite(null)
    setEstados([])
    setEncontroEstado({ ativo: false, encontro: null })
    setRolagens([])
    api
      .estadosDaMesa(mesaId)
      .then((lista) => {
        if (ativo) {
          setEstados(lista)
        }
      })
      .catch(() => undefined)
      .finally(() => {
        if (ativo) {
          setCarregandoEstados(false)
        }
      })
    api
      .encontroDaMesa(mesaId)
      .then((dadosEncontro) => {
        if (ativo) {
          setEncontroEstado(dadosEncontro)
        }
      })
      .catch(() => undefined)
      .finally(() => {
        if (ativo) {
          setCarregandoEncontro(false)
        }
      })
    api
      .rolagensDaMesa(mesaId)
      .then((lista) => {
        if (ativo) {
          setRolagens(lista)
        }
      })
      .catch(() => undefined)
      .finally(() => {
        if (ativo) {
          setCarregandoRolagens(false)
        }
      })
    api
      .mesa(mesaId)
      .then((dados) => {
        if (!ativo) {
          return
        }
        setMesa(dados)
        if (dados.meuPapel === 'MESTRE') {
          setCarregandoConvite(true)
          api
            .conviteDaMesa(mesaId)
            .then((c) => {
              if (ativo) {
                setConvite(c)
              }
            })
            .catch(() => {
              if (ativo) {
                setErroConvite('Não foi possível consultar o convite da mesa.')
              }
            })
            .finally(() => {
              if (ativo) {
                setCarregandoConvite(false)
              }
            })
        }
      })
      .catch((e) => {
        if (ativo) {
          setErro(e instanceof ErroApi ? e.message : 'Não foi possível carregar a mesa.')
        }
      })
      .finally(() => {
        if (ativo) {
          setCarregando(false)
        }
      })
    return () => {
      ativo = false
    }
  }, [mesaId])

  async function gerarNovoConvite() {
    setErroConvite(null)
    setCarregandoConvite(true)
    setCopiado(false)
    try {
      setConvite(await api.gerarConvite(mesaId))
    } catch (e) {
      setErroConvite(e instanceof ErroApi ? e.message : 'Não foi possível gerar o link de convite.')
    } finally {
      setCarregandoConvite(false)
    }
  }

  async function revogarConvite() {
    setErroConvite(null)
    setCarregandoConvite(true)
    setCopiado(false)
    try {
      await api.revogarConvite(mesaId)
      setConvite({ ativo: false, token: null, criadoEm: null })
    } catch (e) {
      setErroConvite(e instanceof ErroApi ? e.message : 'Não foi possível revogar o convite.')
    } finally {
      setCarregandoConvite(false)
    }
  }

  async function copiarLink(link: string) {
    if (!navigator.clipboard) {
      return
    }
    await navigator.clipboard.writeText(link).catch(() => undefined)
    setCopiado(true)
    window.setTimeout(() => setCopiado(false), 2000)
  }

  async function removerJogador(usuarioId: string) {
    setErroParticipante(null)
    setRemovendoId(usuarioId)
    try {
      await api.removerParticipante(mesaId, usuarioId)
      setMesa((atual) =>
        atual
          ? {
              ...atual,
              participantes: atual.participantes.filter((p) => p.usuarioId !== usuarioId),
            }
          : atual,
      )
    } catch (e) {
      setErroParticipante(e instanceof ErroApi ? e.message : 'Não foi possível remover o jogador.')
    } finally {
      setRemovendoId(null)
    }
  }

  const linkConvite =
    convite?.ativo && convite.token ? `${window.location.origin}/?convite=${convite.token}` : null

  return (
    <Container size="md" py="xl">
      <Stack gap="lg">
        <Group justify="space-between">
          <Button variant="subtle" onClick={aoVoltar}>
            ← Minhas mesas
          </Button>
        </Group>

        {carregando && (
          <Center py="xl">
            <Loader />
          </Center>
        )}

        {erro && (
          <Alert color="red" title="Não foi possível abrir a mesa">
            {erro}
          </Alert>
        )}

        {mesa && (
          <>
            <Card withBorder shadow="sm" padding="lg">
              <Stack gap="xs">
                <Group justify="space-between" align="flex-start">
                  <div>
                    <Title order={2}>{mesa.nome}</Title>
                    <Text c="dimmed" size="sm">
                      Sistema: {rotuloSistema(mesa.sistema)}
                    </Text>
                  </div>
                  <Group gap="xs">
                    <Badge color={seloConexao.cor} variant="dot">
                      {seloConexao.texto}
                    </Badge>
                    <Badge color={mesa.meuPapel === 'MESTRE' ? 'violet' : 'blue'}>
                      {mesa.meuPapel === 'MESTRE' ? 'Mestre' : 'Jogador'}
                    </Badge>
                  </Group>
                </Group>
              </Stack>
            </Card>

            {mesa.meuPapel === 'MESTRE' && (
              <Card withBorder shadow="sm" padding="lg">
                <Stack gap="sm">
                  <Title order={4}>Convite por link</Title>
                  {erroConvite && (
                    <Text c="red" size="sm">
                      {erroConvite}
                    </Text>
                  )}
                  {linkConvite ? (
                    <>
                      <Text c="dimmed" size="sm">
                        Envie este link para os jogadores entrarem na mesa:
                      </Text>
                      <TextInput value={linkConvite} readOnly onFocus={(e) => e.currentTarget.select()} />
                      <Group gap="xs">
                        <Button onClick={() => copiarLink(linkConvite)}>
                          {copiado ? 'Copiado!' : 'Copiar link'}
                        </Button>
                        <Button variant="light" onClick={gerarNovoConvite} loading={carregandoConvite}>
                          Gerar novo link
                        </Button>
                        <Button
                          color="red"
                          variant="light"
                          onClick={revogarConvite}
                          loading={carregandoConvite}
                        >
                          Revogar
                        </Button>
                      </Group>
                    </>
                  ) : (
                    <Group justify="space-between" align="center">
                      <Text c="dimmed" size="sm">
                        Nenhum link de convite ativo no momento.
                      </Text>
                      <Button onClick={gerarNovoConvite} loading={carregandoConvite}>
                        Gerar link de convite
                      </Button>
                    </Group>
                  )}
                </Stack>
              </Card>
            )}

            <PainelEncontro
              mesaId={mesaId}
              meuPapel={mesa.meuPapel}
              estados={estados}
              encontroEstado={encontroEstado}
              carregando={carregandoEncontro}
              aoAtualizarEncontro={setEncontroEstado}
            />

            <PainelFichas
              mesaId={mesaId}
              sistema={mesa.sistema}
              usuarioId={usuarioId}
              meuPapel={mesa.meuPapel}
              participantes={mesa.participantes}
            />

            <PainelEstadoFichas
              mesaId={mesaId}
              usuarioId={usuarioId}
              meuPapel={mesa.meuPapel}
              participantes={mesa.participantes}
              estados={estados}
              carregando={carregandoEstados}
              aoAtualizarEstado={atualizarEstadoNaLista}
            />

            <PainelRolagens
              mesaId={mesaId}
              usuarioId={usuarioId}
              meuPapel={mesa.meuPapel}
              estados={estados}
              rolagens={rolagens}
              carregando={carregandoRolagens}
              aoRegistrarRolagem={adicionarRolagemNoHistorico}
              aoAtualizarRolagem={atualizarRolagemNoHistorico}
              aoRemoverRolagem={removerRolagemDoHistorico}
            />

            <Card withBorder shadow="sm" padding="lg">
              <Stack gap="sm">
                <Title order={4}>Participantes ({mesa.participantes.length})</Title>
                {erroParticipante && (
                  <Text c="red" size="sm">
                    {erroParticipante}
                  </Text>
                )}
                {mesa.participantes.map((participante) => (
                  <Paper key={participante.usuarioId} withBorder p="sm">
                    <Group justify="space-between">
                      <Text fw={500}>{participante.nomeExibicao}</Text>
                      <Group gap="xs">
                        <Badge variant="light" color={participante.papel === 'MESTRE' ? 'violet' : 'blue'}>
                          {participante.papel === 'MESTRE' ? 'Mestre' : 'Jogador'}
                        </Badge>
                        {mesa.meuPapel === 'MESTRE' && participante.papel === 'JOGADOR' && (
                          <Button
                            size="xs"
                            color="red"
                            variant="subtle"
                            loading={removendoId === participante.usuarioId}
                            onClick={() => removerJogador(participante.usuarioId)}
                          >
                            Remover
                          </Button>
                        )}
                      </Group>
                    </Group>
                  </Paper>
                ))}
              </Stack>
            </Card>

          </>
        )}
      </Stack>
    </Container>
  )
}
