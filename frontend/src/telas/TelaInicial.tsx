import {
  ActionIcon,
  Alert,
  Button,
  Center,
  Group,
  Loader,
  Menu,
  Modal,
  Select,
  Stack,
  Text,
  TextInput,
  Title,
} from '@mantine/core'
import { useForm } from '@mantine/form'
import { IconDots } from '@tabler/icons-react'
import { useDisclosure } from '@mantine/hooks'
import { useEffect, useState } from 'react'

import { api, ErroApi, rotuloSistema, type MesaResumo, type SistemaResumo, type Usuario } from '../api.ts'
import { Capitular } from '../componentes/Capitular.tsx'
import { tintaNaFila } from '../componentes/pigmentos.ts'
import { TelaMesa } from './TelaMesa.tsx'
import { TelaSistemas } from './TelaSistemas.tsx'
import { ModalEstiloDados } from '../componentes/ModalEstiloDados.tsx'

interface Props {
  usuario: Usuario
  mesaInicialId?: string | null
  erroConvite?: string | null
  aoLimparErroConvite?: () => void
  aoSair: () => void
  /** O usuário mudou algo da conta (ex.: estilo dos dados). */
  aoAtualizarUsuario: (usuario: Usuario) => void
}

export function TelaInicial({
  usuario,
  mesaInicialId,
  erroConvite,
  aoLimparErroConvite,
  aoSair,
  aoAtualizarUsuario,
}: Props) {
  const [meusDadosAberto, setMeusDadosAberto] = useState(false)
  const [mesas, setMesas] = useState<MesaResumo[]>([])
  const [carregando, setCarregando] = useState(true)
  const [erroLista, setErroLista] = useState<string | null>(null)
  const [mesaSelecionadaId, setMesaSelecionadaId] = useState<string | null>(mesaInicialId ?? null)
  const [avisoMesa, setAvisoMesa] = useState<string | null>(null)
  const [saindo, setSaindo] = useState(false)
  const [modalAberta, { open: abrirModal, close: fecharModal }] = useDisclosure(false)
  const [aba, setAba] = useState<'mesas' | 'sistemas'>('mesas')
  const [sistemas, setSistemas] = useState<SistemaResumo[]>([])
  const [excluirAlvo, setExcluirAlvo] = useState<MesaResumo | null>(null)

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
    <div className="pagina">
      <header className="topo">
        <h1 className="marca">Grimorium</h1>
        <nav className="topo-nav" aria-label="Principal">
          <button type="button" aria-current={aba === 'mesas' ? 'page' : undefined} onClick={() => setAba('mesas')}>
            Minhas mesas
          </button>
          <button type="button" aria-current={aba === 'sistemas' ? 'page' : undefined} onClick={() => setAba('sistemas')}>
            Sistemas
          </button>
        </nav>
        <div className="topo-conta">
          <span>Olá, {usuario.nomeExibicao}</span>
          <Button variant="subtle" size="xs" onClick={() => setMeusDadosAberto(true)}>
            Meus dados
          </Button>
          <Button variant="default" size="xs" onClick={sair} loading={saindo}>
            Sair
          </Button>
        </div>
      </header>

      {meusDadosAberto && (
        <ModalEstiloDados
          usuario={usuario}
          aoFechar={() => setMeusDadosAberto(false)}
          aoSalvar={(atualizado) => {
            aoAtualizarUsuario(atualizado)
            setMeusDadosAberto(false)
          }}
        />
      )}

      <main className="pagina-corpo">
        {aba === 'sistemas' && <TelaSistemas />}

        {aba === 'mesas' && (
          <>
            <div className="cabeca">
              <Title order={2} className="titulo">
                Minhas mesas
              </Title>
              <Button onClick={abrirModal}>Nova mesa</Button>
            </div>

            {avisoMesa && (
              <Alert
                color="ambar"
                title="Você saiu da mesa"
                withCloseButton
                onClose={() => setAvisoMesa(null)}
              >
                {avisoMesa}
              </Alert>
            )}

            {erroConvite && (
              <Alert
                color="vermelhao"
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
              <Alert color="vermelhao" title="Erro ao carregar mesas">
                {erroLista}
              </Alert>
            )}

            {!carregando && !erroLista && mesas.length === 0 && (
              <div className="vazio">
                <Capitular nome="Mesa" letra="?" tinta="carvao" />
                <div>
                  <p className="vazio-titulo">Você ainda não participa de nenhuma mesa.</p>
                  <p>Crie uma mesa para mestrar ou aguarde um link de convite.</p>
                  <Button onClick={abrirModal}>Criar primeira mesa</Button>
                </div>
              </div>
            )}

            {!carregando && !erroLista && mesas.length > 0 && (
              <ul className="estante">
                {mesas.map((mesa, indice) => (
                  <li key={mesa.id}>
                    <button
                      type="button"
                      className="tomo"
                      aria-label={`Abrir mesa ${mesa.nome}`}
                      onClick={() => setMesaSelecionadaId(mesa.id)}
                    >
                      <Capitular nome={mesa.nome} tinta={tintaNaFila(indice, mesas.length)} ajuste="cobrir" />
                      <span className="tomo-texto">
                        <span className="tomo-nome">{mesa.nome}</span>
                        <span className="tomo-sistema">{nomeDoSistema(mesa.sistema)}</span>
                        <span className="tomo-papel">
                          {mesa.papel === 'MESTRE' ? 'Você é o mestre' : 'Você é jogador'}
                        </span>
                      </span>
                    </button>
                    {mesa.papel === 'MESTRE' && (
                      <Menu position="bottom-end" withinPortal>
                        <Menu.Target>
                          <ActionIcon
                            className="tomo-acoes"
                            variant="default"
                            aria-label={`Mais ações para a mesa ${mesa.nome}`}
                          >
                            <IconDots size={16} />
                          </ActionIcon>
                        </Menu.Target>
                        <Menu.Dropdown>
                          <Menu.Item color="vermelhao" onClick={() => setExcluirAlvo(mesa)}>
                            Excluir mesa
                          </Menu.Item>
                        </Menu.Dropdown>
                      </Menu>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </>
        )}
      </main>

      {excluirAlvo && (
        <ModalExcluirMesa
          mesa={excluirAlvo}
          aoFechar={() => setExcluirAlvo(null)}
          aoExcluir={() => {
            setMesas((atuais) => atuais.filter((m) => m.id !== excluirAlvo.id))
            setExcluirAlvo(null)
          }}
        />
      )}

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
    </div>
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
            <Text c="vermelhao" size="sm">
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

interface ModalExcluirMesaProps {
  mesa: MesaResumo
  aoFechar: () => void
  aoExcluir: () => void
}

/** Só o mestre. Apaga de vez; para confirmar, digita o nome da mesa. */
function ModalExcluirMesa({ mesa, aoFechar, aoExcluir }: ModalExcluirMesaProps) {
  const [confirmacao, setConfirmacao] = useState('')
  const [excluindo, setExcluindo] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const confere = confirmacao.trim() === mesa.nome.trim()

  async function excluir() {
    if (!confere) {
      return
    }
    setExcluindo(true)
    setErro(null)
    try {
      await api.excluirMesa(mesa.id)
      aoExcluir()
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível excluir a mesa.')
      setExcluindo(false)
    }
  }

  return (
    <Modal opened onClose={aoFechar} title={`Excluir ${mesa.nome}?`} centered>
      <form
        onSubmit={(e) => {
          e.preventDefault()
          void excluir()
        }}
      >
        <Stack gap="sm">
          <Text size="sm">
            Não dá para desfazer. Somem junto todas as fichas e fotos, as rolagens, os encontros, o histórico e o
            convite. Os jogadores perdem o acesso na hora.
          </Text>
          <TextInput
            label={
              <>
                Digite <strong>{mesa.nome}</strong> para confirmar
              </>
            }
            value={confirmacao}
            onChange={(e) => setConfirmacao(e.currentTarget.value)}
            autoComplete="off"
            data-autofocus
          />
          {erro && <Alert color="vermelhao">{erro}</Alert>}
          <Group justify="flex-end">
            <Button variant="default" onClick={aoFechar}>
              Cancelar
            </Button>
            <Button type="submit" color="vermelhao" loading={excluindo} disabled={!confere}>
              Excluir mesa
            </Button>
          </Group>
        </Stack>
      </form>
    </Modal>
  )
}
