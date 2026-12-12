import { Alert, Button, Loader, Modal } from '@mantine/core'
import { useMediaQuery } from '@mantine/hooks'
import { useCallback, useEffect, useState } from 'react'

import { api, type DefinicaoSistema, type Ficha, type Papel, type Participante } from '../api.ts'
import { Capitular } from '../componentes/Capitular.tsx'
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
    <div className="fichas">
      {carregando && <Loader size="sm" />}
      {erro && <Alert color="vermelhao">{erro}</Alert>}

      {!carregando && definicao && fichas.length === 0 && <p className="apagado">Nenhuma ficha ainda.</p>}

      {definicao && fichas.length > 0 && (
        <ul className="linhas">
          {fichas.map((ficha) => {
            const editavel = meuPapel === 'MESTRE' || ficha.donoId === usuarioId
            return (
              <li key={ficha.id} className="ficha">
                <Capitular nome={ficha.nome} tinta={ficha.donoId === null ? 'carvao' : undefined} />
                <div className="ficha-quem">
                  <h3>{ficha.nome}</h3>
                  <span>{nomeDoDono(ficha)}</span>
                </div>
                <dl className="ficha-recursos">
                  {definicao.recursos.map((r) => (
                    <div key={r.chave}>
                      <dt>{r.rotulo} (máx.)</dt>
                      <dd>{ficha.calculados[`recurso_max_${r.chave}`] ?? '?'}</dd>
                    </div>
                  ))}
                </dl>
                <div className="ficha-acoes">
                  {meuPapel === 'MESTRE' && (
                    <Button size="xs" variant="subtle" onClick={() => setHistoricoAlvo(ficha)}>
                      Histórico
                    </Button>
                  )}
                  <Button size="xs" variant="default" onClick={() => setAberta(ficha)}>
                    {editavel ? 'Editar' : 'Ver'}
                  </Button>
                </div>
              </li>
            )
          })}
        </ul>
      )}

      {definicao && (
        <div>
          <Button onClick={() => setAberta(null)}>
            {meuPapel === 'MESTRE' || temFichaPropria ? 'Nova ficha' : 'Criar minha ficha'}
          </Button>
        </div>
      )}

      {definicao && aberta !== undefined && (
        <Modal
          opened
          onClose={() => setAberta(undefined)}
          title={aberta === null ? 'Nova ficha' : aberta.nome}
          size={1080}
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
    </div>
  )
}
