import { ActionIcon, Badge, Button, Checkbox, Loader, NumberInput, Text, TextInput } from '@mantine/core'
import { IconMinus, IconPlus } from '@tabler/icons-react'
import { useState, type FormEvent } from 'react'

import { api, ErroApi, type EstadoFicha, type Papel, type Participante, urlDaFoto } from '../api.ts'
import { Capitular } from './Capitular.tsx'
import { ModalHistoricoFicha } from './ModalHistoricoFicha.tsx'

interface Props {
  mesaId: string
  usuarioId: string
  meuPapel: Papel
  participantes: Participante[]
  estados: EstadoFicha[]
  carregando: boolean
  aoAtualizarEstado: (estado: EstadoFicha) => void
  /** O sistema tem dado de pavor: mostra quem está com ele e os botões de aplicar e tirar. */
  comPavor?: boolean
}

type Saude = 'bem' | 'ferido' | 'critico' | 'caido'

function saudeDe(atual: number, maximo: number): Saude {
  if (maximo <= 0 || atual <= 0) {
    return 'caido'
  }
  const fracao = atual / maximo
  if (fracao > 0.5) {
    return 'bem'
  }
  return fracao > 0.25 ? 'ferido' : 'critico'
}

function rotuloRecurso(chave: string): string {
  const texto = chave.replaceAll('_', ' ')
  return texto.charAt(0).toUpperCase() + texto.slice(1)
}

export function PainelEstadoFichas({
  mesaId,
  usuarioId,
  meuPapel,
  participantes,
  estados,
  carregando,
  aoAtualizarEstado,
  comPavor = false,
}: Props) {
  const [nomeNovo, setNomeNovo] = useState('')
  const [npc, setNpc] = useState(false)
  const [criando, setCriando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [historicoAlvo, setHistoricoAlvo] = useState<{ fichaId: string; nome: string } | null>(null)

  async function criarFicha(e: FormEvent) {
    e.preventDefault()
    const nome = nomeNovo.trim()
    if (!nome) {
      return
    }
    setErro(null)
    setCriando(true)
    try {
      const criado = await api.criarEstadoFicha(mesaId, {
        nomePersonagem: nome,
        donoId: meuPapel === 'MESTRE' && npc ? null : usuarioId,
      })
      aoAtualizarEstado(criado)
      setNomeNovo('')
      setNpc(false)
    } catch (err) {
      setErro(err instanceof ErroApi ? err.message : 'Não foi possível adicionar a ficha.')
    } finally {
      setCriando(false)
    }
  }

  return (
    <div className="grupo">
      {carregando ? (
        <Loader size="sm" />
      ) : estados.length === 0 ? (
        <p className="apagado">Nenhum personagem no controle ao vivo ainda. Adicione o primeiro abaixo.</p>
      ) : (
        <ul className="grupo-lista">
          {estados.map((estado) => (
            <CartaoEstadoFicha
              key={estado.fichaId}
              mesaId={mesaId}
              usuarioId={usuarioId}
              meuPapel={meuPapel}
              participantes={participantes}
              estado={estado}
              aoAtualizar={aoAtualizarEstado}
              comPavor={comPavor}
              aoAbrirHistorico={() => setHistoricoAlvo({ fichaId: estado.fichaId, nome: estado.nomePersonagem })}
            />
          ))}
        </ul>
      )}

      <form onSubmit={criarFicha} className="grupo-novo">
        <TextInput
          label="Adicionar personagem à sessão"
          placeholder="Nome do personagem"
          value={nomeNovo}
          onChange={(e) => setNomeNovo(e.currentTarget.value)}
        />
        <Button type="submit" variant="default" loading={criando} disabled={!nomeNovo.trim()}>
          Adicionar
        </Button>
        {meuPapel === 'MESTRE' && (
          <Checkbox
            label="Ficha de NPC (controlada só pelo mestre)"
            checked={npc}
            onChange={(e) => setNpc(e.currentTarget.checked)}
          />
        )}
        {erro && (
          <Text c="vermelhao" size="sm" role="alert">
            {erro}
          </Text>
        )}
      </form>

      <ModalHistoricoFicha
        mesaId={mesaId}
        fichaId={historicoAlvo?.fichaId ?? null}
        nomePersonagem={historicoAlvo?.nome ?? ''}
        aoFechar={() => setHistoricoAlvo(null)}
      />
    </div>
  )
}

interface CartaoProps {
  mesaId: string
  usuarioId: string
  meuPapel: Papel
  participantes: Participante[]
  estado: EstadoFicha
  aoAtualizar: (estado: EstadoFicha) => void
  aoAbrirHistorico: () => void
  comPavor: boolean
}

function CartaoEstadoFicha({
  mesaId,
  usuarioId,
  meuPapel,
  participantes,
  estado,
  aoAtualizar,
  aoAbrirHistorico,
  comPavor,
}: CartaoProps) {
  const [quantia, setQuantia] = useState(1)
  const [pvTemp, setPvTemp] = useState(estado.pvTemporario)
  const [ocupado, setOcupado] = useState(false)
  const [erro, setErro] = useState<string | null>(null)

  const podeEditar = meuPapel === 'MESTRE' || estado.donoId === usuarioId
  const nomeDono =
    estado.donoId === null
      ? 'NPC'
      : estado.donoId === usuarioId
        ? 'Sua ficha'
        : participantes.find((p) => p.usuarioId === estado.donoId)?.nomeExibicao ?? 'Jogador'

  const fracao = Math.min(1, Math.max(0, estado.pvAtual / Math.max(1, estado.pvMaximo)))

  // Guarda o PV anterior para o número piscar na cor certa quando alguém leva dano ou é curado.
  const [pvVisto, setPvVisto] = useState(estado.pvAtual)
  const [mudanca, setMudanca] = useState<'dano' | 'cura' | null>(null)
  if (pvVisto !== estado.pvAtual) {
    setMudanca(estado.pvAtual < pvVisto ? 'dano' : 'cura')
    setPvVisto(estado.pvAtual)
  }

  async function executar(acao: () => Promise<EstadoFicha>) {
    setErro(null)
    setOcupado(true)
    try {
      const atualizado = await acao()
      setPvTemp(atualizado.pvTemporario)
      aoAtualizar(atualizado)
    } catch (err) {
      setErro(err instanceof ErroApi ? err.message : 'Não foi possível atualizar o estado.')
    } finally {
      setOcupado(false)
    }
  }

  return (
    <li
      className="personagem"
      data-saude={saudeDe(estado.pvAtual, estado.pvMaximo)}
      data-pavor={comPavor && estado.dadoDePavor ? true : undefined}
    >
      <div className="personagem-topo">
        <Capitular
          nome={estado.nomePersonagem}
          tinta={estado.donoId === null ? 'carvao' : undefined}
          foto={urlDaFoto(estado.mesaId, estado.fichaId, estado.fotoVersao)}
        />
        <div className="personagem-quem">
          <h3>{estado.nomePersonagem}</h3>
          <span>{nomeDono}</span>
          {meuPapel === 'MESTRE' && (
            <button type="button" className="link" onClick={aoAbrirHistorico}>
              Histórico
            </button>
          )}
        </div>
        <p className="personagem-pv">
          <span key={estado.pvAtual} className="personagem-pv-atual" data-mudanca={mudanca ?? undefined}>
            {estado.pvAtual}
          </span>
          <span>de {estado.pvMaximo} PV</span>
        </p>
      </div>

      <div
        className="vida"
        role="meter"
        aria-label={`Vida de ${estado.nomePersonagem}`}
        aria-valuemin={0}
        aria-valuemax={estado.pvMaximo}
        aria-valuenow={estado.pvAtual}
      >
        <span style={{ transform: `scaleX(${fracao})` }} />
      </div>

      {podeEditar && (
        <div className="personagem-golpe">
          <NumberInput
            aria-label="Quantidade de dano ou cura"
            min={1}
            value={quantia}
            onChange={(v) => setQuantia(Math.max(1, typeof v === 'number' ? v : Number(v) || 1))}
          />
          <Button
            variant="light"
            color="vermelhao"
            loading={ocupado}
            onClick={() => executar(() => api.aplicarDano(mesaId, estado.fichaId, quantia))}
          >
            Dano
          </Button>
          <Button
            variant="light"
            color="verdete"
            loading={ocupado}
            onClick={() => executar(() => api.aplicarCura(mesaId, estado.fichaId, quantia))}
          >
            Cura
          </Button>
        </div>
      )}

      <dl className="personagem-recursos">
        {estado.recursos.map((recurso) => (
          <div key={recurso.chave}>
            <dt>{rotuloRecurso(recurso.chave)}</dt>
            <dd>
              {podeEditar && (
                <ActionIcon
                  variant="default"
                  aria-label={`Gastar 1 de ${rotuloRecurso(recurso.chave)}`}
                  title="Gastar 1"
                  disabled={ocupado || recurso.disponivel <= 0}
                  onClick={() =>
                    executar(() => api.alterarRecurso(mesaId, estado.fichaId, recurso.chave, recurso.gasto + 1))
                  }
                >
                  <IconMinus size={16} aria-hidden />
                </ActionIcon>
              )}
              <span className="personagem-conta">
                <strong>{recurso.disponivel}</strong> de {recurso.maximo}
              </span>
              {podeEditar && (
                <ActionIcon
                  variant="default"
                  aria-label={`Recuperar 1 de ${rotuloRecurso(recurso.chave)}`}
                  title="Recuperar 1"
                  disabled={ocupado || recurso.gasto <= 0}
                  onClick={() =>
                    executar(() => api.alterarRecurso(mesaId, estado.fichaId, recurso.chave, recurso.gasto - 1))
                  }
                >
                  <IconPlus size={16} aria-hidden />
                </ActionIcon>
              )}
            </dd>
          </div>
        ))}
        {comPavor && (podeEditar || estado.dadoDePavor) && (
          <div className="personagem-pavor">
            <dt>
              Pavor
              {estado.dadoDePavor ? (
                <Badge color="vermelhao" title="Rola junto nos testes e anula os dados menores que ele">
                  d{estado.dadoDePavor}
                </Badge>
              ) : (
                <span className="apagado">sem pavor</span>
              )}
            </dt>
            {podeEditar && (
              <dd>
                <Button
                  size="xs"
                  variant="light"
                  color="vermelhao"
                  loading={ocupado}
                  disabled={estado.dadoDePavor === 12}
                  title={estado.dadoDePavor ? 'Falhou contra o medo de novo: o dado sobe um passo' : undefined}
                  onClick={() => executar(() => api.aplicarPavor(mesaId, estado.fichaId))}
                >
                  {!estado.dadoDePavor ? 'Aplicar pavor' : estado.dadoDePavor === 12 ? 'No máximo' : 'Aumentar'}
                </Button>
                {estado.dadoDePavor ? (
                  <Button
                    size="xs"
                    variant="default"
                    loading={ocupado}
                    onClick={() => executar(() => api.removerPavor(mesaId, estado.fichaId))}
                  >
                    Tirar
                  </Button>
                ) : null}
              </dd>
            )}
          </div>
        )}
        {(podeEditar || estado.pvTemporario > 0) && (
          <div>
            <dt>
              PV temporário
              {estado.pvTemporario > 0 && <Badge color="lapis">+{estado.pvTemporario}</Badge>}
            </dt>
            {podeEditar && (
              <dd>
                <NumberInput
                  aria-label="PV temporário"
                  min={0}
                  value={pvTemp}
                  onChange={(v) => setPvTemp(Math.max(0, typeof v === 'number' ? v : Number(v) || 0))}
                  size="xs"
                  hideControls
                  w={48}
                />
                <Button
                  size="xs"
                  variant="default"
                  loading={ocupado}
                  onClick={() => executar(() => api.definirPvTemporario(mesaId, estado.fichaId, pvTemp))}
                >
                  Definir
                </Button>
              </dd>
            )}
          </div>
        )}
      </dl>

      {erro && (
        <Text c="vermelhao" size="sm" role="alert">
          {erro}
        </Text>
      )}
    </li>
  )
}
