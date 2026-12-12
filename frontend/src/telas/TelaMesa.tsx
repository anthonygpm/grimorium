import { Alert, Button, Center, Group, Loader, Stack, Text, TextInput } from '@mantine/core'
import { IconBook2, IconChevronLeft, IconHexagon, IconShield, IconSwords, IconUsers } from '@tabler/icons-react'
import { useCallback, useEffect, useState } from 'react'

import {
  api,
  ErroApi,
  rotuloSistema,
  urlDaFoto,
  type ConviteInfo,
  type DefinicaoSistema,
  type EncontroEstado,
  type EstadoFicha,
  type MesaDetalhe,
  type Rolagem,
} from '../api.ts'
import { PainelEncontro } from '../componentes/PainelEncontro.tsx'
import { PainelEstadoFichas } from '../componentes/PainelEstadoFichas.tsx'
import { PainelFichas } from '../ficha/PainelFichas.tsx'
import { PainelRolagens } from '../componentes/PainelRolagens.tsx'
import { Capitular } from '../componentes/Capitular.tsx'
import { BandejaDeDados } from '../dados/BandejaDeDados.tsx'
import { type EventoDaMesa, type StatusConexao } from '../ws/stomp.ts'
import { useMesaTempoReal } from '../ws/useMesaTempoReal.ts'

interface Props {
  mesaId: string
  usuarioId: string
  aoVoltar: () => void
  aoSerRemovido?: (mensagem: string) => void
}

const TEXTO_CONEXAO: Record<StatusConexao, string> = {
  conectado: 'Ao vivo',
  conectando: 'Conectando…',
  reconectando: 'Reconectando…',
  desconectado: 'Offline',
}

type Aba = 'combate' | 'grupo' | 'dados' | 'fichas' | 'jogadores'

// No computador, combate e dados ficam sempre à vista; no celular, cada um é uma aba.
const ABAS: { aba: Aba; texto: string; Icone: typeof IconSwords; soNoCelular?: boolean }[] = [
  { aba: 'combate', texto: 'Combate', Icone: IconSwords, soNoCelular: true },
  { aba: 'grupo', texto: 'Grupo', Icone: IconShield },
  { aba: 'dados', texto: 'Dados', Icone: IconHexagon, soNoCelular: true },
  { aba: 'fichas', texto: 'Fichas', Icone: IconBook2 },
  { aba: 'jogadores', texto: 'Jogadores', Icone: IconUsers },
]

const TEMPO_DO_AVISO_MS = 5500

export function TelaMesa({ mesaId, usuarioId, aoVoltar, aoSerRemovido }: Props) {
  const [mesa, setMesa] = useState<MesaDetalhe | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState<string | null>(null)

  const [estados, setEstados] = useState<EstadoFicha[]>([])
  const [carregandoEstados, setCarregandoEstados] = useState(true)
  const [encontroEstado, setEncontroEstado] = useState<EncontroEstado>({ ativo: false, encontro: null })
  const [carregandoEncontro, setCarregandoEncontro] = useState(true)
  const [rolagens, setRolagens] = useState<Rolagem[]>([])
  const [definicao, setDefinicao] = useState<DefinicaoSistema | null>(null)
  const [carregandoRolagens, setCarregandoRolagens] = useState(true)

  const [aba, setAba] = useState<Aba>('grupo')
  // A rolagem que acabou de cair na mesa: é ela que gira na bandeja.
  const [aoVivo, setAoVivo] = useState<Rolagem | null>(null)
  const [avisoVisivel, setAvisoVisivel] = useState(false)

  useEffect(() => {
    if (!aoVivo) {
      return
    }
    const temporizador = window.setTimeout(() => setAvisoVisivel(false), TEMPO_DO_AVISO_MS)
    return () => window.clearTimeout(temporizador)
  }, [aoVivo])

  const atualizarEstadoNaLista = useCallback((atualizado: EstadoFicha) => {
    setEstados((atuais) => {
      const existe = atuais.some((item) => item.fichaId === atualizado.fichaId)
      if (!existe) {
        return [...atuais, atualizado].sort((a, b) => a.nomePersonagem.localeCompare(b.nomePersonagem))
      }
      return atuais.map((item) => (item.fichaId === atualizado.fichaId ? atualizado : item))
    })
  }, [])

  const adicionarRolagemNoHistorico = useCallback((nova: Rolagem) => {
    setRolagens((atuais) => (atuais.some((item) => item.id === nova.id) ? atuais : [nova, ...atuais]))
    // Quem rolou recebe a resposta da API e o evento da mesa: a segunda chegada não gira de novo.
    setAoVivo((atual) => (atual?.id === nova.id ? atual : nova))
    setAvisoVisivel(true)
  }, [])

  const atualizarRolagemNoHistorico = useCallback((atualizada: Rolagem) => {
    setRolagens((atuais) => atuais.map((item) => (item.id === atualizada.id ? atualizada : item)))
  }, [])

  const removerRolagemDoHistorico = useCallback((rolagemId: string) => {
    setRolagens((atuais) => atuais.filter((item) => item.id !== rolagemId))
    setAoVivo((atual) => (atual?.id === rolagemId ? null : atual))
  }, [])

  const aoReceberEvento = useCallback(
    (evento: EventoDaMesa) => {
      if (evento.tipo === 'ESTADO_FICHA_ATUALIZADO' && evento.dados) {
        atualizarEstadoNaLista(evento.dados as EstadoFicha)
        return
      }
      if (evento.tipo === 'FICHA_REMOVIDA' && evento.dados) {
        const { fichaId } = evento.dados as { fichaId?: string }
        if (fichaId) {
          setEstados((atuais) => atuais.filter((e) => e.fichaId !== fichaId))
        }
        return
      }
      if (evento.tipo === 'ENCONTRO_ATUALIZADO' && evento.dados) {
        setEncontroEstado(evento.dados as EncontroEstado)
        return
      }
      if (evento.tipo === 'NOVA_ROLAGEM' && evento.dados) {
        adicionarRolagemNoHistorico(evento.dados as Rolagem)
        return
      }
      if (evento.tipo === 'ROLAGEM_ATUALIZADA' && evento.dados) {
        atualizarRolagemNoHistorico(evento.dados as Rolagem)
        return
      }
      if (evento.tipo === 'ROLAGEM_REMOVIDA' && evento.dados) {
        const dados = evento.dados as { id?: string }
        if (dados.id) {
          removerRolagemDoHistorico(dados.id)
        }
        return
      }
      if (evento.tipo === 'PARTICIPANTE_REMOVIDO') {
        const dados = evento.dados as { motivo?: string } | null
        const mensagem = dados?.motivo ?? 'Você foi removido desta mesa pelo mestre.'
        if (aoSerRemovido) {
          aoSerRemovido(mensagem)
        } else {
          aoVoltar()
        }
      }
    },
    [
      atualizarEstadoNaLista,
      adicionarRolagemNoHistorico,
      atualizarRolagemNoHistorico,
      removerRolagemDoHistorico,
      aoSerRemovido,
      aoVoltar,
    ],
  )

  const statusConexao = useMesaTempoReal(mesaId, aoReceberEvento)

  const [convite, setConvite] = useState<ConviteInfo | null>(null)
  const [carregandoConvite, setCarregandoConvite] = useState(false)
  const [erroConvite, setErroConvite] = useState<string | null>(null)
  const [copiado, setCopiado] = useState(false)

  const [removendoId, setRemovendoId] = useState<string | null>(null)
  const [erroParticipante, setErroParticipante] = useState<string | null>(null)

  useEffect(() => {
    let ativo = true
    setCarregando(true)
    setCarregandoEstados(true)
    setCarregandoEncontro(true)
    setCarregandoRolagens(true)
    setErro(null)
    setConvite(null)
    setEstados([])
    setEncontroEstado({ ativo: false, encontro: null })
    setRolagens([])
    setAoVivo(null)
    api
      .estadosDaMesa(mesaId)
      .then((lista) => {
        if (ativo) {
          setEstados(lista)
        }
      })
      .catch(() => undefined)
      .finally(() => {
        if (ativo) {
          setCarregandoEstados(false)
        }
      })
    api
      .encontroDaMesa(mesaId)
      .then((dadosEncontro) => {
        if (ativo) {
          setEncontroEstado(dadosEncontro)
        }
      })
      .catch(() => undefined)
      .finally(() => {
        if (ativo) {
          setCarregandoEncontro(false)
        }
      })
    api
      .rolagensDaMesa(mesaId)
      .then((lista) => {
        if (ativo) {
          setRolagens(lista)
        }
      })
      .catch(() => undefined)
      .finally(() => {
        if (ativo) {
          setCarregandoRolagens(false)
        }
      })
    api
      .mesa(mesaId)
      .then((dados) => {
        if (!ativo) {
          return
        }
        setMesa(dados)
        // A aba "Da ficha" usa a definição para saber o que rolar e como.
        api
          .definicaoSistema(dados.sistema)
          .then((d) => {
            if (ativo) {
              setDefinicao(d)
            }
          })
          .catch(() => undefined)
        if (dados.meuPapel === 'MESTRE') {
          setCarregandoConvite(true)
          api
            .conviteDaMesa(mesaId)
            .then((c) => {
              if (ativo) {
                setConvite(c)
              }
            })
            .catch(() => {
              if (ativo) {
                setErroConvite('Não foi possível consultar o convite da mesa.')
              }
            })
            .finally(() => {
              if (ativo) {
                setCarregandoConvite(false)
              }
            })
        }
      })
      .catch((e) => {
        if (ativo) {
          setErro(e instanceof ErroApi ? e.message : 'Não foi possível carregar a mesa.')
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
  }, [mesaId])

  async function gerarNovoConvite() {
    setErroConvite(null)
    setCarregandoConvite(true)
    setCopiado(false)
    try {
      setConvite(await api.gerarConvite(mesaId))
    } catch (e) {
      setErroConvite(e instanceof ErroApi ? e.message : 'Não foi possível gerar o link de convite.')
    } finally {
      setCarregandoConvite(false)
    }
  }

  async function revogarConvite() {
    setErroConvite(null)
    setCarregandoConvite(true)
    setCopiado(false)
    try {
      await api.revogarConvite(mesaId)
      setConvite({ ativo: false, token: null, criadoEm: null })
    } catch (e) {
      setErroConvite(e instanceof ErroApi ? e.message : 'Não foi possível revogar o convite.')
    } finally {
      setCarregandoConvite(false)
    }
  }

  async function copiarLink(link: string) {
    if (!navigator.clipboard) {
      return
    }
    await navigator.clipboard.writeText(link).catch(() => undefined)
    setCopiado(true)
    window.setTimeout(() => setCopiado(false), 2000)
  }

  async function removerJogador(usuarioId: string) {
    setErroParticipante(null)
    setRemovendoId(usuarioId)
    try {
      await api.removerParticipante(mesaId, usuarioId)
      setMesa((atual) =>
        atual
          ? {
              ...atual,
              participantes: atual.participantes.filter((p) => p.usuarioId !== usuarioId),
            }
          : atual,
      )
    } catch (e) {
      setErroParticipante(e instanceof ErroApi ? e.message : 'Não foi possível remover o jogador.')
    } finally {
      setRemovendoId(null)
    }
  }

  const linkConvite =
    convite?.ativo && convite.token ? `${window.location.origin}/?convite=${convite.token}` : null

  const daVez = encontroEstado.encontro?.combatentes.find((c) => c.turnoAtual) ?? null

  return (
    <div className="mesa" data-aba={aba}>
      <header className="mesa-topo">
        <button type="button" className="mesa-voltar" onClick={aoVoltar}>
          <IconChevronLeft size={20} aria-hidden />
          Minhas mesas
        </button>
        {mesa && (
          <>
            <h1 className="titulo mesa-nome">{mesa.nome}</h1>
            <dl className="mesa-dados">
              <div>
                <dt>Sistema</dt>
                <dd>{definicao?.nome ?? rotuloSistema(mesa.sistema)}</dd>
              </div>
              <div>
                <dt>Você é</dt>
                <dd>{mesa.meuPapel === 'MESTRE' ? 'Mestre' : 'Jogador'}</dd>
              </div>
              <div>
                <dt>Conexão</dt>
                <dd className="conexao" data-status={statusConexao} role="status">
                  {TEXTO_CONEXAO[statusConexao]}
                </dd>
              </div>
            </dl>
          </>
        )}
      </header>

      {carregando && (
        <Center py="xl">
          <Loader />
        </Center>
      )}

      {erro && (
        <Alert color="vermelhao" title="Não foi possível abrir a mesa">
          {erro}
        </Alert>
      )}

      {mesa && (
        <>
          {encontroEstado.encontro && daVez && (
            <button type="button" className="vez" onClick={() => setAba('combate')}>
              <Capitular
                nome={daVez.nome}
                tinta={daVez.npc ? 'carvao' : undefined}
                foto={(() => {
                  const estado = daVez.fichaId ? estados.find((e) => e.fichaId === daVez.fichaId) : undefined
                  return estado ? urlDaFoto(mesaId, estado.fichaId, estado.fotoVersao) : null
                })()}
              />
              <span>
                Vez de <strong>{daVez.nome}</strong>
              </span>
              <span className="vez-rodada">Rodada {encontroEstado.encontro.rodada}</span>
            </button>
          )}

          <div className="mesa-corpo">
            <div className="mesa-principal">
              <section className="mesa-combate" data-secao="combate" aria-label="Combate">
                <PainelEncontro
                  mesaId={mesaId}
                  meuPapel={mesa.meuPapel}
                  estados={estados}
                  encontroEstado={encontroEstado}
                  carregando={carregandoEncontro}
                  aoAtualizarEncontro={setEncontroEstado}
                />
              </section>

              <nav className="abas" aria-label="Partes da mesa">
                {ABAS.map(({ aba: alvo, texto, Icone, soNoCelular }) => (
                  <button
                    key={alvo}
                    type="button"
                    data-alvo={alvo}
                    data-so-celular={soNoCelular || undefined}
                    aria-current={aba === alvo ? 'true' : undefined}
                    onClick={() => setAba(alvo)}
                  >
                    <Icone size={22} stroke={1.75} aria-hidden />
                    {texto}
                  </button>
                ))}
              </nav>

              <section data-secao="grupo" aria-label="Grupo">
                <PainelEstadoFichas
                  mesaId={mesaId}
                  usuarioId={usuarioId}
                  meuPapel={mesa.meuPapel}
                  participantes={mesa.participantes}
                  estados={estados}
                  carregando={carregandoEstados}
                  aoAtualizarEstado={atualizarEstadoNaLista}
                  comPavor={Boolean(definicao?.dadoDePavor)}
                />
              </section>

              <section data-secao="fichas" aria-label="Fichas">
                <PainelFichas
                  mesaId={mesaId}
                  sistema={mesa.sistema}
                  usuarioId={usuarioId}
                  meuPapel={mesa.meuPapel}
                  participantes={mesa.participantes}
                />
              </section>

              <section data-secao="jogadores" aria-label="Jogadores">
                <Stack gap="xl">
                  {mesa.meuPapel === 'MESTRE' && (
                    <div className="convite">
                      <h2 className="subtitulo">Convite por link</h2>
                      {erroConvite && (
                        <Text c="vermelhao" size="sm" role="alert">
                          {erroConvite}
                        </Text>
                      )}
                      {linkConvite ? (
                        <>
                          <p>Envie este link para os jogadores entrarem na mesa:</p>
                          <div className="convite-link">
                            <TextInput
                              aria-label="Link de convite"
                              value={linkConvite}
                              readOnly
                              onFocus={(e) => e.currentTarget.select()}
                            />
                            <Button onClick={() => copiarLink(linkConvite)}>
                              {copiado ? 'Copiado!' : 'Copiar link'}
                            </Button>
                          </div>
                          <Group gap="xs">
                            <Button size="xs" variant="default" onClick={gerarNovoConvite} loading={carregandoConvite}>
                              Gerar novo link
                            </Button>
                            <Button
                              size="xs"
                              color="vermelhao"
                              variant="subtle"
                              onClick={revogarConvite}
                              loading={carregandoConvite}
                            >
                              Revogar
                            </Button>
                          </Group>
                        </>
                      ) : (
                        <>
                          <p>Nenhum link de convite ativo no momento.</p>
                          <div>
                            <Button onClick={gerarNovoConvite} loading={carregandoConvite}>
                              Gerar link de convite
                            </Button>
                          </div>
                        </>
                      )}
                    </div>
                  )}

                  <div>
                    <h2 className="subtitulo">Participantes ({mesa.participantes.length})</h2>
                    {erroParticipante && (
                      <Text c="vermelhao" size="sm" role="alert">
                        {erroParticipante}
                      </Text>
                    )}
                    <ul className="linhas">
                      {mesa.participantes.map((participante) => (
                        <li key={participante.usuarioId} className="participante">
                          <Capitular nome={participante.nomeExibicao} />
                          <div>
                            <strong>{participante.nomeExibicao}</strong>
                            <span>{participante.papel === 'MESTRE' ? 'Mestre' : 'Jogador'}</span>
                          </div>
                          {mesa.meuPapel === 'MESTRE' && participante.papel === 'JOGADOR' && (
                            <Button
                              size="xs"
                              color="vermelhao"
                              variant="subtle"
                              loading={removendoId === participante.usuarioId}
                              onClick={() => removerJogador(participante.usuarioId)}
                            >
                              Remover
                            </Button>
                          )}
                        </li>
                      ))}
                    </ul>
                  </div>
                </Stack>
              </section>
            </div>

            <aside className="mesa-rolagens" data-secao="dados" aria-label="Rolagens">
              <PainelRolagens
                mesaId={mesaId}
                usuarioId={usuarioId}
                meuPapel={mesa.meuPapel}
                estados={estados}
                rolagens={rolagens}
                aoVivoId={aoVivo?.id ?? null}
                carregando={carregandoRolagens}
                aoRegistrarRolagem={adicionarRolagemNoHistorico}
                aoAtualizarRolagem={atualizarRolagemNoHistorico}
                aoRemoverRolagem={removerRolagemDoHistorico}
                definicao={definicao}
              />
            </aside>
          </div>

          {/* No celular, quem está em outra aba também vê o dado cair. */}
          {aoVivo && avisoVisivel && aba !== 'dados' && (
            <button type="button" className="aviso-dado" aria-label="Ver rolagens" onClick={() => setAba('dados')}>
              <BandejaDeDados rolagem={aoVivo} animar compacta />
            </button>
          )}
        </>
      )}
    </div>
  )
}
