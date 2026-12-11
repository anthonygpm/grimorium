import { Alert, Badge, Button, Center, Group, Loader, Modal, Paper, Stack, Text } from '@mantine/core'
import { useCallback, useEffect, useState } from 'react'

import { api, ErroApi, type RegistroAlteracaoFicha, type TipoAlteracaoFicha } from '../api.ts'

interface Props {
  mesaId: string
  fichaId: string | null
  nomePersonagem: string
  aoFechar: () => void
}

const ROTULO_TIPO: Record<TipoAlteracaoFicha, { cor: string; texto: string }> = {
  PV: { cor: 'red', texto: 'PV' },
  PV_TEMPORARIO: { cor: 'cyan', texto: 'PV temp' },
  RECURSO: { cor: 'violet', texto: 'Recurso' },
  VALOR_BASE: { cor: 'blue', texto: 'Valor base' },
  FICHA: { cor: 'gray', texto: 'Ficha' },
}

function formatarDataHora(iso: string): string {
  const data = new Date(iso)
  if (Number.isNaN(data.getTime())) {
    return iso
  }
  return data.toLocaleString('pt-BR', {
    day: '2-digit',
    month: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

export function ModalHistoricoFicha({ mesaId, fichaId, nomePersonagem, aoFechar }: Props) {
  const [registros, setRegistros] = useState<RegistroAlteracaoFicha[]>([])
  const [carregando, setCarregando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)

  const carregar = useCallback(async (id: string) => {
    setErro(null)
    setCarregando(true)
    try {
      setRegistros(await api.historicoDaFicha(mesaId, id))
    } catch (err) {
      setErro(err instanceof ErroApi ? err.message : 'Não foi possível carregar o histórico da ficha.')
    } finally {
      setCarregando(false)
    }
  }, [mesaId])

  useEffect(() => {
    if (!fichaId) {
      setRegistros([])
      setErro(null)
      return
    }
    let ativo = true
    setErro(null)
    setCarregando(true)
    api
      .historicoDaFicha(mesaId, fichaId)
      .then((lista) => {
        if (ativo) {
          setRegistros(lista)
        }
      })
      .catch((err) => {
        if (ativo) {
          setErro(err instanceof ErroApi ? err.message : 'Não foi possível carregar o histórico da ficha.')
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
  }, [mesaId, fichaId])

  return (
    <Modal
      opened={fichaId !== null}
      onClose={aoFechar}
      title={`Histórico de alterações — ${nomePersonagem}`}
      size="lg"
    >
      <Stack gap="sm">
        <Group justify="space-between">
          <Text size="xs" c="dimmed">
            Registro visível apenas para o mestre (últimas 100 alterações).
          </Text>
          {fichaId && (
            <Button size="xs" variant="subtle" onClick={() => carregar(fichaId)} loading={carregando}>
              Atualizar
            </Button>
          )}
        </Group>

        {carregando && (
          <Center py="md">
            <Loader size="sm" />
          </Center>
        )}

        {erro && <Alert color="red">{erro}</Alert>}

        {!carregando && !erro && registros.length === 0 && (
          <Text c="dimmed" size="sm">
            Nenhuma alteração registrada para esta ficha ainda.
          </Text>
        )}

        {!carregando && registros.length > 0 && (
          <Stack gap="xs">
            {registros.map((reg) => {
              const selo = ROTULO_TIPO[reg.tipo]
              const mudanca =
                reg.valorAnterior !== null && reg.valorNovo !== null
                  ? `${reg.valorAnterior} → ${reg.valorNovo}`
                  : (reg.valorNovo ?? reg.valorAnterior ?? '')
              return (
                <Paper key={reg.id} withBorder p="xs">
                  <Stack gap={4}>
                    <Group justify="space-between" wrap="wrap">
                      <Group gap="xs">
                        <Badge size="xs" color={selo.cor} variant="light">
                          {selo.texto}
                        </Badge>
                        <Text size="sm" fw={600}>
                          {reg.campo}
                        </Text>
                        {mudanca && (
                          <Text size="sm" c="dimmed">
                            {mudanca}
                          </Text>
                        )}
                      </Group>
                      <Text size="xs" c="dimmed">
                        {reg.autorNome} • {formatarDataHora(reg.ocorridoEm)}
                      </Text>
                    </Group>
                    {reg.detalhe && (
                      <Text size="xs" c="dimmed">
                        {reg.detalhe}
                      </Text>
                    )}
                  </Stack>
                </Paper>
              )
            })}
          </Stack>
        )}
      </Stack>
    </Modal>
  )
}
