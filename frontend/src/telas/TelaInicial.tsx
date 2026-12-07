import { Badge, Button, Card, Center, Group, Stack, Text, Title } from '@mantine/core'
import { useEffect, useState } from 'react'

import { api, type Usuario } from '../api.ts'

interface Props {
  usuario: Usuario
  aoSair: () => void
}

/** Tela provisória do usuário logado. As mesas entram no próximo PR. */
export function TelaInicial({ usuario, aoSair }: Props) {
  const [bancoOk, setBancoOk] = useState<boolean | null>(null)
  const [saindo, setSaindo] = useState(false)

  useEffect(() => {
    api.status().then((s) => setBancoOk(s.bancoDisponivel)).catch(() => setBancoOk(false))
  }, [])

  async function sair() {
    setSaindo(true)
    await api.sair().catch(() => undefined)
    aoSair()
  }

  return (
    <Center mih="100vh" p="md">
      <Card withBorder shadow="sm" padding="xl" w={420}>
        <Stack gap="md">
          <Title order={2}>Olá, {usuario.nomeExibicao}!</Title>
          <Text c="dimmed">Suas mesas vão aparecer aqui.</Text>
          <Group gap="xs">
            <Badge color="green">Logado</Badge>
            {bancoOk !== null && (
              <Badge color={bancoOk ? 'green' : 'red'}>{bancoOk ? 'Banco conectado' : 'Banco indisponível'}</Badge>
            )}
          </Group>
          <Button variant="default" onClick={sair} loading={saindo}>Sair</Button>
        </Stack>
      </Card>
    </Center>
  )
}
