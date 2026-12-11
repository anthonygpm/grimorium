import { Alert, Badge, Button, Card, Center, Group, Loader, Modal, Stack, Table, Text, Title } from '@mantine/core'
import { useMediaQuery } from '@mantine/hooks'
import { useCallback, useEffect, useState } from 'react'

import { api, type DefinicaoSistema, type Ficha, type Papel, type Participante } from '../api.ts'
import { ModalHistoricoFicha } from '../componentes/ModalHistoricoFicha.tsx'
import { EditorDeFicha } from './EditorDeFicha.tsx'

interface Props {
  mesaId: string
  sistema: string
  usuarioId: string
  meuPapel: Papel
  participantes: Participante[]
}

/** Lista as fichas da mesa e abre o editor para criar, ver ou editar. */
export function PainelFichas({ mesaId, sistema, usuarioId, meuPapel, participantes }: Props) {
  const [definicao, setDefinicao] = useState<DefinicaoSistema | null>(null)
  const [fichas, setFichas] = useState<Ficha[]>([])
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState<string | null>(null)
  // undefined = fechado; null = ficha nova
  const [aberta, setAberta] = useState<Ficha | null | undefined>(undefined)
  const [historicoAlvo, setHistoricoAlvo] = useState<Ficha | null>(null)
  const telaPequena = useMediaQuery('(max-width: 48em)')

  const carregarFichas = useCallback(
    () => api.fichasDaMesa(mesaId).then(setFichas),
    [mesaId],
  )

  useEffect(() => {
    let ativo = true
    Promise.all([api.definicaoSistema(sistema), api.fichasDaMesa(mesaId)])
      .then(([def, lista]) => {
        if (ativo) {
          setDefinicao(def)
          setFichas(lista)
        }
      })
      .catch(() => ativo && setErro('Não foi possível carregar as fichas.'))
      .finally(() => ativo && setCarregando(false))
    return () => {
      ativo = false
    }
  }, [mesaId, sistema])

  function nomeDoDono(ficha: Ficha): string {
    if (ficha.donoId === null) {
      return 'NPC'
    }
    return participantes.find((p) => p.usuarioId === ficha.donoId)?.nomeExibicao ?? 'Ex-participante'
  }

  async function aoSalvar() {
    setAberta(undefined)
    await carregarFichas().catch(() => setErro('Não foi possível atualizar a lista de fichas.'))
  }

  const temFichaPropria = fichas.some((f) => f.donoId === usuarioId)

  return (
    <Card withBorder shadow="sm" padding="lg">
      <Stack gap="sm">
        <Group justify="space-between">
          <Title order={4}>Fichas</Title>
          {definicao && (
            <Button size="xs" onClick={() => setAberta(null)}>
              {meuPapel === 'MESTRE' ? 'Nova ficha' : temFichaPropria ? 'Nova ficha' : 'Criar minha ficha'}
            </Button>
          )}
        </Group>

        {carregando && (
          <Center py="md">
            <Loader size="sm" />
          </Center>
        )}
        {erro && <Alert color="red">{erro}</Alert>}

        {!carregando && definicao && fichas.length === 0 && (
          <Text c="dimmed" size="sm">
            Nenhuma ficha ainda.
          </Text>
        )}

        {definicao && fichas.length > 0 && (
          <Table highlightOnHover verticalSpacing="xs">
            <Table.Thead>
              <Table.Tr>
                <Table.Th>Personagem</Table.Th>
                <Table.Th>Dono</Table.Th>
                {definicao.recursos.map((r) => (
                  <Table.Th key={r.chave} ta="right">
                    {r.rotulo} (máx.)
                  </Table.Th>
                ))}
                <Table.Th />
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {fichas.map((ficha) => {
                const editavel = meuPapel === 'MESTRE' || ficha.donoId === usuarioId
                return (
                  <Table.Tr key={ficha.id}>
                    <Table.Td fw={500}>{ficha.nome}</Table.Td>
                    <Table.Td>
                      {ficha.donoId === null ? <Badge color="gray">NPC</Badge> : nomeDoDono(ficha)}
                    </Table.Td>
                    {definicao.recursos.map((r) => (
                      <Table.Td key={r.chave} ta="right">
                        {ficha.calculados[`recurso_max_${r.chave}`] ?? '—'}
                      </Table.Td>
                    ))}
                    <Table.Td ta="right">
                      <Group gap="xs" justify="flex-end" wrap="nowrap">
                        {meuPapel === 'MESTRE' && (
                          <Button size="xs" variant="subtle" onClick={() => setHistoricoAlvo(ficha)}>
                            Histórico
                          </Button>
                        )}
                        <Button size="xs" variant="light" onClick={() => setAberta(ficha)}>
                          {editavel ? 'Editar' : 'Ver'}
                        </Button>
                      </Group>
                    </Table.Td>
                  </Table.Tr>
                )
              })}
            </Table.Tbody>
          </Table>
        )}
      </Stack>

      {definicao && aberta !== undefined && (
        <Modal
          opened
          onClose={() => setAberta(undefined)}
          title={aberta === null ? 'Nova ficha' : aberta.nome}
          size="xl"
          fullScreen={telaPequena}
        >
          <EditorDeFicha
            mesaId={mesaId}
            usuarioId={usuarioId}
            meuPapel={meuPapel}
            participantes={participantes}
            definicao={definicao}
            ficha={aberta}
            aoSalvar={aoSalvar}
            aoCancelar={() => setAberta(undefined)}
          />
        </Modal>
      )}

      <ModalHistoricoFicha
        mesaId={mesaId}
        fichaId={historicoAlvo?.id ?? null}
        nomePersonagem={historicoAlvo?.nome ?? ''}
        aoFechar={() => setHistoricoAlvo(null)}
      />
    </Card>
  )
}
