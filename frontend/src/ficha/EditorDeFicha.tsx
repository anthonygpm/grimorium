import {
  Alert,
  Badge,
  Button,
  Card,
  Checkbox,
  Group,
  NumberInput,
  Select,
  SimpleGrid,
  Stack,
  Table,
  Text,
  TextInput,
  Title,
  Tooltip,
} from '@mantine/core'
import { useEffect, useMemo, useRef, useState } from 'react'

import {
  api,
  ErroApi,
  type DefinicaoSistema,
  type Ficha,
  type Papel,
  type Participante,
  type ValoresBase,
} from '../api.ts'
import { comSinal, montarLayout, valorDoCampo, type Secao } from './layoutDaFicha.ts'

interface Props {
  mesaId: string
  usuarioId: string
  meuPapel: Papel
  participantes: Participante[]
  definicao: DefinicaoSistema
  /** null = ficha nova */
  ficha: Ficha | null
  aoSalvar: (ficha: Ficha) => void
  aoCancelar: () => void
}

const NPC = '__npc__'

/**
 * Tela da ficha montada a partir da definição do sistema: nenhum campo é fixo no código.
 * Os valores calculados vêm sempre do servidor (pré-visualização enquanto edita).
 */
export function EditorDeFicha({ mesaId, usuarioId, meuPapel, participantes, definicao, ficha, aoSalvar, aoCancelar }: Props) {
  const mestre = meuPapel === 'MESTRE'
  const podeEditar = ficha === null || mestre || ficha.donoId === usuarioId
  const secoes = useMemo(() => montarLayout(definicao), [definicao])

  const [nome, setNome] = useState(ficha?.nome ?? '')
  const [dono, setDono] = useState<string>(mestre ? NPC : usuarioId)
  const [valores, setValores] = useState<ValoresBase>(ficha?.valoresBase ?? {})
  const [calculados, setCalculados] = useState<Record<string, number>>(ficha?.calculados ?? {})
  const [errosCampo, setErrosCampo] = useState<Record<string, string>>({})
  const [erro, setErro] = useState<string | null>(null)
  const [salvando, setSalvando] = useState(false)
  const [alterado, setAlterado] = useState(false)

  // Pré-visualização no servidor, 300 ms depois da última mudança.
  const pedidoAtual = useRef<AbortController | null>(null)
  useEffect(() => {
    if (!alterado && ficha !== null) {
      return
    }
    const temporizador = window.setTimeout(() => {
      pedidoAtual.current?.abort()
      const controle = new AbortController()
      pedidoAtual.current = controle
      api
        .preVisualizarFicha(mesaId, valores, controle.signal)
        .then((resultado) => {
          setCalculados(resultado)
          setErrosCampo({})
        })
        .catch((e) => {
          if (e instanceof ErroApi) {
            setErrosCampo(e.campos)
          }
        })
    }, 300)
    return () => window.clearTimeout(temporizador)
  }, [mesaId, valores, alterado, ficha])

  function alterar(chave: string, valor: number | boolean) {
    setValores((anteriores) => ({ ...anteriores, [chave]: valor }))
    setAlterado(true)
  }

  async function salvar() {
    setErro(null)
    if (!nome.trim()) {
      setErro('Dê um nome à ficha.')
      return
    }
    setSalvando(true)
    try {
      const pedido = { nome: nome.trim(), valoresBase: valores, donoId: dono === NPC ? null : dono }
      const salva = ficha === null
        ? await api.criarFicha(mesaId, pedido)
        : await api.atualizarFicha(mesaId, ficha.id, pedido)
      aoSalvar(salva)
    } catch (e) {
      if (e instanceof ErroApi) {
        setErrosCampo(e.campos)
        setErro(e.message)
      } else {
        setErro('Não foi possível conectar à API.')
      }
    } finally {
      setSalvando(false)
    }
  }

  const jogadores = participantes.filter((p) => p.papel === 'JOGADOR')

  return (
    <Stack gap="md">
      <Group align="flex-end" grow>
        <TextInput
          label="Nome do personagem"
          value={nome}
          onChange={(e) => setNome(e.currentTarget.value)}
          disabled={!podeEditar}
          maxLength={80}
        />
        {ficha === null && mestre && (
          <Select
            label="Dono"
            value={dono}
            onChange={(v) => setDono(v ?? NPC)}
            allowDeselect={false}
            data={[
              { value: NPC, label: 'NPC (só o mestre vê)' },
              ...jogadores.map((j) => ({ value: j.usuarioId, label: j.nomeExibicao })),
            ]}
          />
        )}
      </Group>

      {definicao.recursos.length > 0 && (
        <Group gap="xs">
          {definicao.recursos.map((recurso) => (
            <Badge key={recurso.chave} size="lg" variant="light">
              {recurso.rotulo}: {calculados[`recurso_max_${recurso.chave}`] ?? '—'}
            </Badge>
          ))}
          {!podeEditar && <Badge color="gray">Somente leitura</Badge>}
        </Group>
      )}

      {secoes.map((secao) => (
        <SecaoDaFicha
          key={secao.chave}
          secao={secao}
          valores={valores}
          calculados={calculados}
          errosCampo={errosCampo}
          podeEditar={podeEditar}
          aoAlterar={alterar}
        />
      ))}

      {erro && <Alert color="red">{erro}</Alert>}

      <Group justify="flex-end">
        <Button variant="default" onClick={aoCancelar}>
          {podeEditar ? 'Cancelar' : 'Fechar'}
        </Button>
        {podeEditar && (
          <Button onClick={salvar} loading={salvando}>
            {ficha === null ? 'Criar ficha' : 'Salvar'}
          </Button>
        )}
      </Group>
    </Stack>
  )
}

interface SecaoProps {
  secao: Secao
  valores: ValoresBase
  calculados: Record<string, number>
  errosCampo: Record<string, string>
  podeEditar: boolean
  aoAlterar: (chave: string, valor: number | boolean) => void
}

function SecaoDaFicha({ secao, valores, calculados, errosCampo, podeEditar, aoAlterar }: SecaoProps) {
  const inteiros = secao.linhas.filter((l) => l.tipo === 'inteiro')
  const marcados = secao.linhas.filter((l) => l.tipo === 'marcado')
  const booleanos = secao.linhas.filter((l) => l.tipo === 'booleano')
  const soValores = secao.linhas.filter((l) => l.tipo === 'valor')

  return (
    <Card withBorder padding="md">
      <Stack gap="sm">
        <Title order={5}>{secao.rotulo}</Title>

        {inteiros.length > 0 && (
          <SimpleGrid cols={{ base: 2, sm: 3 }}>
            {inteiros.map((linha) => {
              const { campo, derivadoAoLado } = linha
              const intervalo = campo.min !== null && campo.max !== null ? `${campo.min} a ${campo.max}` : undefined
              return (
                <NumberInput
                  key={campo.chave}
                  label={campo.rotulo}
                  description={intervalo}
                  value={valorDoCampo(campo, valores) as number}
                  onChange={(v) => aoAlterar(campo.chave, typeof v === 'number' ? v : 0)}
                  allowDecimal={false}
                  // Fora do intervalo é permitido: o sistema só avisa (#13), nunca bloqueia.
                  clampBehavior="none"
                  disabled={!podeEditar}
                  error={errosCampo[campo.chave]}
                  rightSectionWidth={derivadoAoLado ? 56 : undefined}
                  rightSection={
                    derivadoAoLado && (
                      <Tooltip label={derivadoAoLado.rotulo}>
                        <Badge variant="light">{comSinal(calculados[derivadoAoLado.chave])}</Badge>
                      </Tooltip>
                    )
                  }
                />
              )
            })}
          </SimpleGrid>
        )}

        {marcados.length > 0 && (
          <Text size="xs" c="dimmed">
            Passe o mouse nas caixas para ver o que cada uma marca (ex.: proficiente, especialista).
          </Text>
        )}

        {marcados.length > 0 && (
          <Table verticalSpacing={4} highlightOnHover>
            <Table.Tbody>
              {marcados.map((linha) => (
                <Table.Tr key={linha.derivado.chave}>
                  <Table.Td w={1}>
                    <Group gap={6} wrap="nowrap">
                      {linha.marcadores.map((marcador) => (
                        <Tooltip key={marcador.chave} label={marcador.rotulo}>
                          <Checkbox
                            size="xs"
                            aria-label={marcador.rotulo}
                            checked={valorDoCampo(marcador, valores) as boolean}
                            onChange={(e) => aoAlterar(marcador.chave, e.currentTarget.checked)}
                            disabled={!podeEditar}
                          />
                        </Tooltip>
                      ))}
                    </Group>
                  </Table.Td>
                  <Table.Td>{linha.derivado.rotulo}</Table.Td>
                  <Table.Td ta="right" fw={600}>
                    {comSinal(calculados[linha.derivado.chave])}
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        )}

        {booleanos.map((linha) => (
          <Checkbox
            key={linha.campo.chave}
            label={linha.campo.rotulo}
            checked={valorDoCampo(linha.campo, valores) as boolean}
            onChange={(e) => aoAlterar(linha.campo.chave, e.currentTarget.checked)}
            disabled={!podeEditar}
          />
        ))}

        {soValores.length > 0 && (
          <SimpleGrid cols={{ base: 2, sm: 4 }}>
            {soValores.map((linha) => (
              <Card key={linha.derivado.chave} withBorder padding="xs">
                <Text size="xs" c="dimmed">
                  {linha.derivado.rotulo}
                </Text>
                <Text fw={700} size="lg">
                  {calculados[linha.derivado.chave] ?? '—'}
                </Text>
              </Card>
            ))}
          </SimpleGrid>
        )}
      </Stack>
    </Card>
  )
}
