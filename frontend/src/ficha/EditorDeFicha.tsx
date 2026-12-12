import {
  Alert,
  Button,
  Checkbox,
  NumberInput,
  Select,
  Stack,
  TextInput,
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
  urlDaFoto,
} from '../api.ts'
import { Capitular } from '../componentes/Capitular.tsx'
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
  // Chave do personagem pronto escolhido (só ao criar): a ficha nasce com a foto dele.
  const [pronto, setPronto] = useState<string | null>(null)
  const prontos = ficha === null ? (definicao.personagens ?? []) : []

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
      const pedido = {
        nome: nome.trim(),
        valoresBase: valores,
        donoId: dono === NPC ? null : dono,
        personagem: ficha === null ? pronto : null,
      }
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
      {prontos.length > 0 && (
        <Select
          label="Usar personagem pronto"
          description="Preenche o nome, os valores e a foto. Dá para ajustar tudo antes de salvar."
          placeholder="Criar do zero"
          clearable
          value={pronto}
          data={prontos.map((p) => ({ value: p.chave, label: p.descricao ? `${p.nome} (${p.descricao})` : p.nome }))}
          onChange={(chave) => {
            setPronto(chave)
            const escolhido = prontos.find((p) => p.chave === chave)
            if (escolhido) {
              setNome(escolhido.nome)
              setValores({ ...escolhido.valoresBase })
              setAlterado(true)
            }
          }}
        />
      )}
      <div className="editor-topo">
        <Capitular
          nome={nome || 'Ficha'}
          letra={nome ? undefined : '?'}
          tinta={nome ? undefined : 'carvao'}
          foto={
            prontos.find((p) => p.chave === pronto)?.foto ??
            (ficha ? urlDaFoto(mesaId, ficha.id, ficha.fotoVersao) : null)
          }
        />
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
        {definicao.recursos.length > 0 && (
          <dl className="ficha-recursos">
            {definicao.recursos.map((recurso) => (
              <div key={recurso.chave}>
                <dt>{recurso.rotulo}</dt>
                <dd>{calculados[`recurso_max_${recurso.chave}`] ?? '?'}</dd>
              </div>
            ))}
          </dl>
        )}
      </div>
      {!podeEditar && <p className="apagado">Somente leitura</p>}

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

      {erro && <Alert color="vermelhao">{erro}</Alert>}

      <div className="editor-rodape">
        <Button variant="default" onClick={aoCancelar}>
          {podeEditar ? 'Cancelar' : 'Fechar'}
        </Button>
        {podeEditar && (
          <Button onClick={salvar} loading={salvando}>
            {ficha === null ? 'Criar ficha' : 'Salvar'}
          </Button>
        )}
      </div>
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
  const atributos = inteiros.filter((l) => l.derivadoAoLado !== null)
  const campos = inteiros.filter((l) => l.derivadoAoLado === null)
  const marcados = secao.linhas.filter((l) => l.tipo === 'marcado')
  const booleanos = secao.linhas.filter((l) => l.tipo === 'booleano')
  const soValores = secao.linhas.filter((l) => l.tipo === 'valor')

  return (
    <section className="secao-ficha">
      <h3>{secao.rotulo}</h3>

      {atributos.length > 0 && (
        <div className="atributos">
          {atributos.map(({ campo, derivadoAoLado }) => (
            <div key={campo.chave} className="atributo">
              <label htmlFor={`campo-${campo.chave}`}>{campo.rotulo}</label>
              <output title={derivadoAoLado?.rotulo}>
                {derivadoAoLado && comSinal(calculados[derivadoAoLado.chave])}
              </output>
              {derivadoAoLado && !derivadoAoLado.rotulo.includes(campo.rotulo) && <span>{derivadoAoLado.rotulo}</span>}
              <NumberInput
                id={`campo-${campo.chave}`}
                value={valorDoCampo(campo, valores) as number}
                onChange={(v) => aoAlterar(campo.chave, typeof v === 'number' ? v : 0)}
                allowDecimal={false}
                // Fora do intervalo é permitido: o sistema só avisa (#13), nunca bloqueia.
                clampBehavior="none"
                disabled={!podeEditar}
                error={errosCampo[campo.chave]}
              />
            </div>
          ))}
        </div>
      )}

      {soValores.length > 0 && (
        <dl className="valores">
          {soValores.map((linha) => (
            <div key={linha.derivado.chave}>
              <dt>{linha.derivado.rotulo}</dt>
              <dd>{calculados[linha.derivado.chave] ?? '?'}</dd>
            </div>
          ))}
        </dl>
      )}

      {campos.length > 0 && (
        <div className="campos">
          {campos.map(({ campo }) => (
            <NumberInput
              key={campo.chave}
              label={campo.rotulo}
              description={campo.min !== null && campo.max !== null ? `${campo.min} a ${campo.max}` : undefined}
              value={valorDoCampo(campo, valores) as number}
              onChange={(v) => aoAlterar(campo.chave, typeof v === 'number' ? v : 0)}
              allowDecimal={false}
              clampBehavior="none"
              disabled={!podeEditar}
              error={errosCampo[campo.chave]}
            />
          ))}
        </div>
      )}

      {marcados.length > 0 && (
        <>
          <p className="apagado">
            Passe o mouse ou toque nas caixas para ver o que cada uma marca (ex.: proficiente, especialista).
          </p>
          <ul className="pericias">
            {marcados.map((linha) => (
              <li key={linha.derivado.chave}>
                <span className="pericia-marcas">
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
                </span>
                <span>{linha.derivado.rotulo}</span>
                <strong>{comSinal(calculados[linha.derivado.chave])}</strong>
              </li>
            ))}
          </ul>
        </>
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
    </section>
  )
}
