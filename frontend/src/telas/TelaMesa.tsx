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
  Title,
} from '@mantine/core'
import { useEffect, useState } from 'react'

import { api, ErroApi, rotuloSistema, type MesaDetalhe } from '../api.ts'
import { type StatusConexao } from '../ws/stomp.ts'
import { useMesaTempoReal } from '../ws/useMesaTempoReal.ts'

interface Props {
  mesaId: string
  aoVoltar: () => void
}

const BADGE_CONEXAO: Record<StatusConexao, { cor: string; texto: string }> = {
  conectado: { cor: 'green', texto: 'Ao vivo' },
  conectando: { cor: 'gray', texto: 'Conectando...' },
  reconectando: { cor: 'yellow', texto: 'Reconectando...' },
  desconectado: { cor: 'red', texto: 'Offline' },
}

export function TelaMesa({ mesaId, aoVoltar }: Props) {
  const [mesa, setMesa] = useState<MesaDetalhe | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState<string | null>(null)
  const statusConexao = useMesaTempoReal(mesaId)
  const seloConexao = BADGE_CONEXAO[statusConexao]

  useEffect(() => {
    let ativo = true
    setCarregando(true)
    setErro(null)
    api
      .mesa(mesaId)
      .then((dados) => {
        if (ativo) {
          setMesa(dados)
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

            <Card withBorder shadow="sm" padding="lg">
              <Stack gap="sm">
                <Title order={4}>Participantes ({mesa.participantes.length})</Title>
                {mesa.participantes.map((participante) => (
                  <Paper key={participante.usuarioId} withBorder p="sm">
                    <Group justify="space-between">
                      <Text fw={500}>{participante.nomeExibicao}</Text>
                      <Badge variant="light" color={participante.papel === 'MESTRE' ? 'violet' : 'blue'}>
                        {participante.papel === 'MESTRE' ? 'Mestre' : 'Jogador'}
                      </Badge>
                    </Group>
                  </Paper>
                ))}
              </Stack>
            </Card>

            <Alert color="violet" variant="light" title="Mesa pronta">
              Convites por link, fichas e rolagens em tempo real entram nas próximas entregas.
            </Alert>
          </>
        )}
      </Stack>
    </Container>
  )
}
