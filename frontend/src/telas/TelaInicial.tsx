import {
  Alert,
  Badge,
  Button,
  Card,
  Center,
  Container,
  Group,
  Loader,
  Modal,
  Paper,
  Select,
  SimpleGrid,
  Stack,
  Tabs,
  Text,
  TextInput,
  Title,
} from '@mantine/core'
import { useForm } from '@mantine/form'
import { useDisclosure } from '@mantine/hooks'
import { useEffect, useState } from 'react'

import { api, ErroApi, rotuloSistema, type MesaResumo, type SistemaResumo, type Usuario } from '../api.ts'
import { TelaMesa } from './TelaMesa.tsx'
import { TelaSistemas } from './TelaSistemas.tsx'

interface Props {
  usuario: Usuario
  mesaInicialId?: string | null
  erroConvite?: string | null
  aoLimparErroConvite?: () => void
  aoSair: () => void
}

export function TelaInicial({ usuario, mesaInicialId, erroConvite, aoLimparErroConvite, aoSair }: Props) {
  const [mesas, setMesas] = useState<MesaResumo[]>([])
  const [carregando, setCarregando] = useState(true)
  const [erroLista, setErroLista] = useState<string | null>(null)
  const [mesaSelecionadaId, setMesaSelecionadaId] = useState<string | null>(mesaInicialId ?? null)
  const [avisoMesa, setAvisoMesa] = useState<string | null>(null)
  const [saindo, setSaindo] = useState(false)
  const [modalAberta, { open: abrirModal, close: fecharModal }] = useDisclosure(false)
  const [aba, setAba] = useState<string | null>('mesas')
  const [sistemas, setSistemas] = useState<SistemaResumo[]>([])

  // Nomes dos sistemas para os cartões das mesas e a lista ao criar mesa.
  // Recarrega ao voltar para "Minhas mesas", caso um sistema tenha sido importado ou arquivado.
  useEffect(() => {
    if (aba !== 'mesas' || mesaSelecionadaId !== null) {
      return
    }
    let ativo = true
    api
      .sistemas()
      .then((lista) => {
        if (ativo) {
          setSistemas(lista)
        }
      })
      .catch(() => undefined)
    return () => {
      ativo = false
    }
  }, [aba, mesaSelecionadaId])

  const nomeDoSistema = (slug: string) => sistemas.find((s) => s.id === slug)?.nome ?? rotuloSistema(slug)

  useEffect(() => {
    if (mesaInicialId) {
      setMesaSelecionadaId(mesaInicialId)
    }
  }, [mesaInicialId])

  useEffect(() => {
    if (mesaSelecionadaId !== null) {
      return
    }
    let ativo = true
    setCarregando(true)
    api
      .mesas()
      .then((dados) => {
        if (ativo) {
          setMesas(dados)
          setErroLista(null)
        }
      })
      .catch((e) => {
        if (ativo) {
          setErroLista(e instanceof ErroApi ? e.message : 'Não foi possível carregar suas mesas.')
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
  }, [mesaSelecionadaId])

  async function sair() {
    setSaindo(true)
    await api.sair().catch(() => undefined)
    aoSair()
  }

  if (mesaSelecionadaId) {
    return (
      <TelaMesa
        mesaId={mesaSelecionadaId}
        usuarioId={usuario.id}
        aoVoltar={() => setMesaSelecionadaId(null)}
        aoSerRemovido={(mensagem) => {
          setAvisoMesa(mensagem)
          setMesaSelecionadaId(null)
        }}
      />
    )
  }

  return (
    <Container size="md" py="xl">
      <Stack gap="xl">
        <Group justify="space-between" align="center">
          <div>
            <Title order={1}>Grimorium</Title>
            <Text c="dimmed" size="sm">
              Olá, {usuario.nomeExibicao}
            </Text>
          </div>
          <Button variant="default" onClick={sair} loading={saindo}>
            Sair
          </Button>
        </Group>

        <Tabs value={aba} onChange={setAba}>
          <Tabs.List>
            <Tabs.Tab value="mesas">Minhas mesas</Tabs.Tab>
            <Tabs.Tab value="sistemas">Sistemas</Tabs.Tab>
          </Tabs.List>
        </Tabs>

        {aba === 'sistemas' && <TelaSistemas />}

        {aba === 'mesas' && (
          <>
            <Group justify="space-between" align="center">
              <Title order={2}>Minhas mesas</Title>
              <Button onClick={abrirModal}>Nova mesa</Button>
            </Group>

            {avisoMesa && (
              <Alert
                color="yellow"
                title="Você saiu da mesa"
                withCloseButton
                onClose={() => setAvisoMesa(null)}
              >
                {avisoMesa}
              </Alert>
            )}

            {erroConvite && (
              <Alert
                color="red"
                title="Não foi possível entrar pelo convite"
                withCloseButton
                onClose={aoLimparErroConvite}
              >
                {erroConvite}
              </Alert>
            )}

            {carregando && (
              <Center py="xl">
                <Loader />
              </Center>
            )}

            {erroLista && (
              <Alert color="red" title="Erro ao carregar mesas">
                {erroLista}
              </Alert>
            )}

            {!carregando && !erroLista && mesas.length === 0 && (
              <Paper withBorder p="xl" ta="center">
                <Stack gap="sm" align="center">
                  <Text fw={500}>Você ainda não participa de nenhuma mesa.</Text>
                  <Text c="dimmed" size="sm">
                    Crie uma mesa para mestrar ou aguarde um link de convite.
                  </Text>
                  <Button onClick={abrirModal}>Criar primeira mesa</Button>
                </Stack>
              </Paper>
            )}

            {!carregando && !erroLista && mesas.length > 0 && (
              <SimpleGrid cols={{ base: 1, sm: 2 }} spacing="md">
                {mesas.map((mesa) => (
                  <Card key={mesa.id} withBorder shadow="sm" padding="lg">
                    <Stack gap="sm" justify="space-between" h="100%">
                      <div>
                        <Group justify="space-between" align="flex-start" wrap="nowrap">
                          <Title order={4}>{mesa.nome}</Title>
                          <Badge color={mesa.papel === 'MESTRE' ? 'violet' : 'blue'} variant="light">
                            {mesa.papel === 'MESTRE' ? 'Mestre' : 'Jogador'}
                          </Badge>
                        </Group>
                        <Text c="dimmed" size="sm" mt={4}>
                          {nomeDoSistema(mesa.sistema)}
                        </Text>
                      </div>
                      <Button variant="light" fullWidth onClick={() => setMesaSelecionadaId(mesa.id)}>
                        Abrir mesa
                      </Button>
                    </Stack>
                  </Card>
                ))}
              </SimpleGrid>
            )}
          </>
        )}
      </Stack>

      <ModalCriarMesa
        sistemas={sistemas}
        aberta={modalAberta}
        aoFechar={fecharModal}
        aoCriar={(nova) => {
          setMesas((atuais) => [
            {
              id: nova.id,
              nome: nova.nome,
              sistema: nova.sistema,
              papel: nova.meuPapel,
              criadoEm: nova.criadoEm,
            },
            ...atuais,
          ])
          fecharModal()
          setMesaSelecionadaId(nova.id)
        }}
      />
    </Container>
  )
}

interface ModalProps {
  sistemas: SistemaResumo[]
  aberta: boolean
  aoFechar: () => void
  aoCriar: (mesa: Awaited<ReturnType<typeof api.criarMesa>>) => void
}

function ModalCriarMesa({ sistemas, aberta, aoFechar, aoCriar }: ModalProps) {
  // Sistemas arquivados não aparecem para mesa nova.
  const opcoes = sistemas.filter((s) => !s.arquivado).map((s) => ({ value: s.id, label: s.nome }))
  const [erro, setErro] = useState<string | null>(null)
  const [enviando, setEnviando] = useState(false)

  const form = useForm({
    initialValues: { nome: '', sistema: 'dnd5e' },
    validate: {
      nome: (valor) => {
        const tamanho = valor.trim().length
        return tamanho < 2 || tamanho > 80 ? 'Entre 2 e 80 caracteres' : null
      },
      sistema: (valor) => (valor.trim().length < 2 ? 'Escolha um sistema' : null),
    },
  })

  const enviar = form.onSubmit(async (valores) => {
    setErro(null)
    setEnviando(true)
    try {
      const criada = await api.criarMesa({
        nome: valores.nome.trim(),
        sistema: valores.sistema,
      })
      form.reset()
      aoCriar(criada)
    } catch (e) {
      if (e instanceof ErroApi) {
        form.setErrors(e.campos)
        setErro(e.message)
      } else {
        setErro('Não foi possível conectar à API.')
      }
    } finally {
      setEnviando(false)
    }
  })

  return (
    <Modal opened={aberta} onClose={aoFechar} title="Criar nova mesa" centered>
      <form onSubmit={enviar}>
        <Stack gap="sm">
          <TextInput
            label="Nome da mesa"
            placeholder="Ex.: A Mina Perdida de Phandelver"
            {...form.getInputProps('nome')}
          />
          <Select
            label="Sistema"
            data={opcoes}
            description="Para usar outro sistema, importe na aba Sistemas."
            allowDeselect={false}
            {...form.getInputProps('sistema')}
          />
          {erro && (
            <Text c="red" size="sm">
              {erro}
            </Text>
          )}
          <Group justify="flex-end" mt="xs">
            <Button variant="default" onClick={aoFechar}>
              Cancelar
            </Button>
            <Button type="submit" loading={enviando}>
              Criar mesa
            </Button>
          </Group>
        </Stack>
      </form>
    </Modal>
  )
}
