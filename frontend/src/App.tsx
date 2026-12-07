import { Badge, Card, Center, Group, Loader, Stack, Text, Title } from '@mantine/core'
import { useEffect, useState } from 'react'

import { buscarStatus, type StatusResponse } from './api.ts'

type Estado =
  | { tipo: 'carregando' }
  | { tipo: 'ok'; status: StatusResponse }
  | { tipo: 'erro'; mensagem: string }

export default function App() {
  const [estado, setEstado] = useState<Estado>({ tipo: 'carregando' })

  useEffect(() => {
    buscarStatus()
      .then((status) => setEstado({ tipo: 'ok', status }))
      .catch((erro: Error) => setEstado({ tipo: 'erro', mensagem: erro.message }))
  }, [])

  return (
    <Center mih="100vh" p="md">
      <Card withBorder shadow="sm" padding="xl" w={420}>
        <Stack gap="md">
          <Title order={1}>Grimorium</Title>
          <Text c="dimmed">Fichas, vida e rolagens da sua mesa de RPG.</Text>

          {estado.tipo === 'carregando' && (
            <Group gap="xs">
              <Loader size="sm" />
              <Text size="sm">Conectando à API…</Text>
            </Group>
          )}

          {estado.tipo === 'ok' && (
            <Group gap="xs">
              <Badge color="green">API no ar</Badge>
              <Badge color={estado.status.bancoDisponivel ? 'green' : 'red'}>
                {estado.status.bancoDisponivel ? 'Banco conectado' : 'Banco indisponível'}
              </Badge>
            </Group>
          )}

          {estado.tipo === 'erro' && (
            <Badge color="red">API fora do ar: {estado.mensagem}</Badge>
          )}
        </Stack>
      </Card>
    </Center>
  )
}
