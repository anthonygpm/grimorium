import { Alert, Badge, Button, Center, Group, Loader, Modal, Stack, Text } from '@mantine/core'
import { useCallback, useEffect, useState } from 'react'

import { api, ErroApi, type RegistroAlteracaoFicha, type TipoAlteracaoFicha } from '../api.ts'

interface Props {
  mesaId: string
  fichaId: string | null
  nomePersonagem: string
  aoFechar: () => void
}

const ROTULO_TIPO: Record<TipoAlteracaoFicha, { cor: string; texto: string }> = {
  PV: { cor: 'vermelhao', texto: 'PV' },
  PV_TEMPORARIO: { cor: 'lapis', texto: 'PV temp' },
  RECURSO: { cor: 'murice', texto: 'Recurso' },
  VALOR_BASE: { cor: 'verdete', texto: 'Valor base' },
  PAVOR: { cor: 'vermelhao', texto: 'Pavor' },
  FICHA: { cor: 'pedra', texto: 'Ficha' },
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
      title={`Histórico de ${nomePersonagem}`}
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

        {erro && <Alert color="vermelhao">{erro}</Alert>}

        {!carregando && !erro && registros.length === 0 && (
          <Text c="dimmed" size="sm">
            Nenhuma alteração registrada para esta ficha ainda.
          </Text>
        )}

        {!carregando && registros.length > 0 && (
          <ul className="linhas">
            {registros.map((reg) => {
              const selo = ROTULO_TIPO[reg.tipo]
              return (
                <li key={reg.id} className="registro">
                  <Badge color={selo.cor}>{selo.texto}</Badge>
                  <div className="registro-texto">
                    <p>
                      <strong>{reg.campo.replaceAll('_', ' ')}</strong>{' '}
                      {reg.valorAnterior !== null && reg.valorNovo !== null ? (
                        <>
                          de {reg.valorAnterior} para {reg.valorNovo}
                        </>
                      ) : (
                        (reg.valorNovo ?? reg.valorAnterior)
                      )}
                    </p>
                    {reg.detalhe && <p className="apagado">{reg.detalhe}</p>}
                  </div>
                  <div className="registro-autor">
                    <span>{reg.autorNome}</span>
                    <time dateTime={reg.ocorridoEm}>{formatarDataHora(reg.ocorridoEm)}</time>
                  </div>
                </li>
              )
            })}
          </ul>
        )}
      </Stack>
    </Modal>
  )
}
