import {
  Alert,
  Anchor,
  Badge,
  Button,
  Center,
  FileInput,
  Group,
  List,
  Loader,
  Modal,
  Stack,
  Tabs,
  Text,
  Textarea,
  Title,
} from '@mantine/core'
import { useCallback, useEffect, useState } from 'react'

import { api, ErroApi, type ErroDeDefinicao, type ImpactoNaFicha, type SistemaResumo } from '../api.ts'
import { Capitular } from '../componentes/Capitular.tsx'
import { tintaNaFila } from '../componentes/pigmentos.ts'

const LINK_FORMATO = 'https://github.com/anthonygpm/grimorium/blob/main/docs/formato-sistema.md'

/**
 * Página "Sistemas": todos os sistemas do site. Qualquer pessoa importa um sistema novo;
 * só quem importou atualiza ou arquiva. Os que vêm com o Grimorium (D&D 5e) não mudam por aqui.
 */
export function TelaSistemas() {
  const [sistemas, setSistemas] = useState<SistemaResumo[]>([])
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState<string | null>(null)
  const [aviso, setAviso] = useState<string | null>(null)
  // null = fechado; { sistema: null } = importar novo; { sistema } = atualizar
  const [modal, setModal] = useState<{ sistema: SistemaResumo | null } | null>(null)
  const [arquivando, setArquivando] = useState<string | null>(null)

  const carregar = useCallback(async () => {
    try {
      setSistemas(await api.sistemas())
      setErro(null)
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível carregar os sistemas.')
    } finally {
      setCarregando(false)
    }
  }, [])

  useEffect(() => {
    void carregar()
  }, [carregar])

  async function alternarArquivado(sistema: SistemaResumo) {
    setArquivando(sistema.id)
    setAviso(null)
    try {
      await api.arquivarSistema(sistema.id, !sistema.arquivado)
      setAviso(
        sistema.arquivado
          ? `"${sistema.nome}" voltou a aparecer ao criar mesa.`
          : `"${sistema.nome}" foi arquivado. As mesas que já usam continuam normais.`,
      )
      await carregar()
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível alterar o sistema.')
    } finally {
      setArquivando(null)
    }
  }

  async function baixarJson(sistema: SistemaResumo) {
    try {
      const definicao = await api.definicaoSistema(sistema.id)
      const arquivo = new Blob([JSON.stringify(definicao, null, 2)], { type: 'application/json' })
      const link = document.createElement('a')
      link.href = URL.createObjectURL(arquivo)
      link.download = `${sistema.id}.json`
      link.click()
      URL.revokeObjectURL(link.href)
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível baixar o JSON.')
    }
  }

  // Ativos primeiro, depois os arquivados; cada grupo em ordem alfabética (vem assim da API).
  const ordenados = [...sistemas.filter((s) => !s.arquivado), ...sistemas.filter((s) => s.arquivado)]

  return (
    <>
      <div className="cabeca">
        <div>
          <Title order={2} className="titulo">
            Sistemas
          </Title>
          <Text c="dimmed">
            Sistemas importados ficam disponíveis para todos. Só quem importou pode atualizar ou arquivar.
          </Text>
        </div>
        <Button onClick={() => setModal({ sistema: null })}>Importar sistema</Button>
      </div>

      {aviso && (
        <Alert color="verdete" withCloseButton onClose={() => setAviso(null)}>
          {aviso}
        </Alert>
      )}
      {erro && (
        <Alert color="vermelhao" withCloseButton onClose={() => setErro(null)}>
          {erro}
        </Alert>
      )}

      {carregando ? (
        <Center py="xl">
          <Loader />
        </Center>
      ) : (
        <ul className="sistemas">
          {ordenados.map((sistema, indice) => (
            <li key={sistema.id} className="sistema" data-arquivado={sistema.arquivado || undefined}>
              <Capitular nome={sistema.nome} tinta={sistema.arquivado ? 'carvao' : tintaNaFila(indice, ordenados.length)} />
              <div className="sistema-texto">
                <div className="sistema-nome">
                  <h3>{sistema.nome}</h3>
                  {sistema.embutido && <Badge color="pedra">Vem com o Grimorium</Badge>}
                  {sistema.meu && <Badge color="ouro">Importado por você</Badge>}
                  {sistema.arquivado && <Badge color="ambar">Arquivado</Badge>}
                </div>
                {sistema.descricao && <p>{sistema.descricao}</p>}
                <dl className="sistema-dados">
                  <div>
                    <dt>Id</dt>
                    <dd>
                      <code>{sistema.id}</code>
                    </dd>
                  </div>
                  <div>
                    <dt>Versão</dt>
                    <dd>{sistema.versao}</dd>
                  </div>
                  {!sistema.embutido && sistema.autorNome && !sistema.meu && (
                    <div>
                      <dt>Importado por</dt>
                      <dd>{sistema.autorNome}</dd>
                    </div>
                  )}
                </dl>
              </div>
              <div className="sistema-acoes">
                {sistema.meu && (
                  <>
                    <Button size="xs" variant="light" onClick={() => setModal({ sistema })}>
                      Atualizar
                    </Button>
                    <Button
                      size="xs"
                      variant="default"
                      loading={arquivando === sistema.id}
                      onClick={() => alternarArquivado(sistema)}
                    >
                      {sistema.arquivado ? 'Desarquivar' : 'Arquivar'}
                    </Button>
                  </>
                )}
                <Button size="xs" variant="subtle" onClick={() => baixarJson(sistema)}>
                  Baixar JSON
                </Button>
              </div>
            </li>
          ))}
        </ul>
      )}

      {/* Montado só quando aberto: cada abertura começa do zero. */}
      {modal && (
        <ModalJsonSistema
          sistema={modal.sistema}
          aoFechar={() => setModal(null)}
          aoConcluir={(mensagem) => {
            setModal(null)
            setAviso(mensagem)
            void carregar()
          }}
        />
      )}
    </>
  )
}

interface ModalProps {
  /** null = importar sistema novo; senão, atualizar este. */
  sistema: SistemaResumo | null
  aoFechar: () => void
  aoConcluir: (mensagem: string) => void
}

function ModalJsonSistema({ sistema, aoFechar, aoConcluir }: ModalProps) {
  const [aba, setAba] = useState<string | null>('arquivo')
  const [arquivo, setArquivo] = useState<File | null>(null)
  const [texto, setTexto] = useState('')
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [erros, setErros] = useState<ErroDeDefinicao[]>([])
  const [impactos, setImpactos] = useState<ImpactoNaFicha[]>([])

  async function escolherArquivo(escolhido: File | null) {
    setArquivo(escolhido)
    setImpactos([])
    setErros([])
    setErro(null)
    setTexto(escolhido ? await escolhido.text() : '')
  }

  async function enviar(confirmar: boolean) {
    if (!texto.trim()) {
      setErro(aba === 'arquivo' ? 'Escolha um arquivo .json.' : 'Cole o JSON do sistema.')
      return
    }
    setEnviando(true)
    setErro(null)
    setErros([])
    try {
      if (sistema === null) {
        const criado = await api.importarSistema(texto)
        aoConcluir(`"${criado.nome}" foi importado e já pode ser usado ao criar mesa.`)
      } else {
        const resultado = await api.atualizarSistema(sistema.id, texto, confirmar)
        const ajuste =
          resultado.fichasAjustadas === 0
            ? ''
            : resultado.fichasAjustadas === 1
              ? ' 1 ficha foi ajustada.'
              : ` ${resultado.fichasAjustadas} fichas foram ajustadas.`
        aoConcluir(`"${resultado.sistema.nome}" foi atualizado para a versão ${resultado.sistema.versao}.${ajuste}`)
      }
    } catch (e) {
      if (e instanceof ErroApi) {
        setErro(e.message)
        setErros(e.erros)
        setImpactos(e.status === 409 ? e.impactos : [])
      } else {
        setErro('Não foi possível conectar à API.')
      }
    } finally {
      setEnviando(false)
    }
  }

  const titulo = sistema === null ? 'Importar sistema' : `Atualizar "${sistema.nome}"`

  return (
    <Modal opened onClose={aoFechar} title={titulo} size="lg" centered>
      <Stack gap="sm">
        <Text size="sm" c="dimmed">
          {sistema === null
            ? 'Envie a definição do sistema em JSON. '
            : `A nova versão vale na hora para todas as mesas que usam o sistema. O id precisa continuar "${sistema.id}". `}
          <Anchor href={LINK_FORMATO} target="_blank" rel="noreferrer" size="sm">
            Ver o formato
          </Anchor>
        </Text>

        <Tabs value={aba} onChange={setAba}>
          <Tabs.List>
            <Tabs.Tab value="arquivo">Enviar arquivo</Tabs.Tab>
            <Tabs.Tab value="colar">Colar JSON</Tabs.Tab>
          </Tabs.List>
          <Tabs.Panel value="arquivo" pt="sm">
            <FileInput
              label="Arquivo da definição"
              placeholder="Escolher arquivo .json"
              accept="application/json,.json"
              value={arquivo}
              onChange={(escolhido) => void escolherArquivo(escolhido)}
              clearable
            />
            {arquivo && texto && (
              <Text size="xs" c="dimmed" mt={4}>
                Arquivo lido. Para ajustar algo antes de enviar, use a aba “Colar JSON”.
              </Text>
            )}
          </Tabs.Panel>
          <Tabs.Panel value="colar" pt="sm">
            <Textarea
              label="JSON da definição"
              placeholder='{ "formato": 1, "id": "meu-sistema", ... }'
              value={texto}
              onChange={(evento) => {
                setTexto(evento.currentTarget.value)
                setImpactos([])
              }}
              autosize
              minRows={10}
              maxRows={18}
              classNames={{ input: 'campo-codigo' }}
            />
          </Tabs.Panel>
        </Tabs>

        {erro && impactos.length === 0 && (
          <Alert color="vermelhao" title={erro}>
            {erros.length > 0 && (
              <List size="sm" spacing={2}>
                {erros.map((item, i) => (
                  <List.Item key={i}>
                    {item.caminho ? <code>{item.caminho}</code> : 'Arquivo'}: {item.mensagem}
                  </List.Item>
                ))}
              </List>
            )}
          </Alert>
        )}

        {impactos.length > 0 && (
          <Alert color="ambar" title={erro ?? 'Confirme a atualização'}>
            <Stack gap="xs">
              <Text size="sm">
                Estes valores saem das fichas e o campo volta ao padrão. A mudança fica no histórico de cada ficha.
              </Text>
              {impactos.map((impacto) => (
                <div key={impacto.fichaId}>
                  <Text size="sm" fw={600}>
                    {impacto.fichaNome}{' '}
                    <Text span size="xs" c="dimmed">
                      (mesa {impacto.mesaNome})
                    </Text>
                  </Text>
                  <List size="sm" spacing={2}>
                    {impacto.campos.map((campo) => (
                      <List.Item key={campo.chave}>
                        <code>{campo.chave}</code> = {campo.valorAtual ?? 'vazio'} ({campo.motivo})
                      </List.Item>
                    ))}
                  </List>
                </div>
              ))}
            </Stack>
          </Alert>
        )}

        <Group justify="flex-end" mt="xs">
          <Button variant="default" onClick={aoFechar}>
            Cancelar
          </Button>
          {impactos.length > 0 ? (
            <Button color="ambar" loading={enviando} onClick={() => enviar(true)}>
              Confirmar atualização
            </Button>
          ) : (
            <Button loading={enviando} onClick={() => enviar(false)}>
              {sistema === null ? 'Importar' : 'Atualizar'}
            </Button>
          )}
        </Group>
      </Stack>
    </Modal>
  )
}
