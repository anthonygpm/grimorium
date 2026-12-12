import { ActionIcon, Alert, Button, Group, Loader, Menu, Modal, Select, Stack, Text } from '@mantine/core'
import { useMediaQuery } from '@mantine/hooks'
import { IconDots } from '@tabler/icons-react'
import { useCallback, useEffect, useState } from 'react'

import { api, ErroApi, urlDaFoto, type DefinicaoSistema, type Ficha, type Papel, type Participante } from '../api.ts'
import { Capitular } from '../componentes/Capitular.tsx'
import { ModalFotoFicha } from '../componentes/ModalFotoFicha.tsx'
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
  const [excluirAlvo, setExcluirAlvo] = useState<Ficha | null>(null)
  const [donoAlvo, setDonoAlvo] = useState<Ficha | null>(null)
  const [fotoAlvo, setFotoAlvo] = useState<Ficha | null>(null)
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
                <Capitular
                  nome={ficha.nome}
                  tinta={ficha.donoId === null ? 'carvao' : undefined}
                  foto={urlDaFoto(mesaId, ficha.id, ficha.fotoVersao)}
                />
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
                  {editavel && (
                    <Menu position="bottom-end" withinPortal>
                      <Menu.Target>
                        <ActionIcon variant="subtle" aria-label={`Mais ações para ${ficha.nome}`}>
                          <IconDots size={16} />
                        </ActionIcon>
                      </Menu.Target>
                      <Menu.Dropdown>
                        <Menu.Item onClick={() => setFotoAlvo(ficha)}>
                          {ficha.fotoVersao ? 'Trocar foto' : 'Adicionar foto'}
                        </Menu.Item>
                        {meuPapel === 'MESTRE' && (
                          <Menu.Item onClick={() => setDonoAlvo(ficha)}>Trocar dono</Menu.Item>
                        )}
                        <Menu.Item color="vermelhao" onClick={() => setExcluirAlvo(ficha)}>
                          Excluir ficha
                        </Menu.Item>
                      </Menu.Dropdown>
                    </Menu>
                  )}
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

      {excluirAlvo && (
        <ModalExcluirFicha
          mesaId={mesaId}
          ficha={excluirAlvo}
          aoFechar={() => setExcluirAlvo(null)}
          aoExcluir={async () => {
            setExcluirAlvo(null)
            await carregarFichas().catch(() => setErro('Não foi possível atualizar a lista de fichas.'))
          }}
        />
      )}

      {fotoAlvo && (
        <ModalFotoFicha
          mesaId={mesaId}
          ficha={fotoAlvo}
          aoFechar={() => setFotoAlvo(null)}
          aoSalvar={async () => {
            setFotoAlvo(null)
            await carregarFichas().catch(() => setErro('Não foi possível atualizar a lista de fichas.'))
          }}
        />
      )}

      {donoAlvo && (
        <ModalTrocarDono
          mesaId={mesaId}
          ficha={donoAlvo}
          participantes={participantes}
          aoFechar={() => setDonoAlvo(null)}
          aoTrocar={async () => {
            setDonoAlvo(null)
            await carregarFichas().catch(() => setErro('Não foi possível atualizar a lista de fichas.'))
          }}
        />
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

interface ModalExcluirProps {
  mesaId: string
  ficha: Ficha
  aoFechar: () => void
  aoExcluir: () => void
}

/** Confirmação antes de excluir: não dá para desfazer. */
function ModalExcluirFicha({ mesaId, ficha, aoFechar, aoExcluir }: ModalExcluirProps) {
  const [excluindo, setExcluindo] = useState(false)
  const [erro, setErro] = useState<string | null>(null)

  async function excluir() {
    setExcluindo(true)
    setErro(null)
    try {
      await api.excluirFicha(mesaId, ficha.id)
      aoExcluir()
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível excluir a ficha.')
      setExcluindo(false)
    }
  }

  return (
    <Modal opened onClose={aoFechar} title={`Excluir ${ficha.nome}?`} centered>
      <Stack gap="sm">
        <Text size="sm">
          Não dá para desfazer. Saem junto a vida e os recursos na mesa, o histórico de alterações e o lugar no
          encontro ativo. As rolagens já feitas continuam no histórico da mesa.
        </Text>
        {erro && <Alert color="vermelhao">{erro}</Alert>}
        <Group justify="flex-end">
          <Button variant="default" onClick={aoFechar}>
            Cancelar
          </Button>
          <Button color="vermelhao" loading={excluindo} onClick={excluir}>
            Excluir ficha
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}

interface ModalDonoProps {
  mesaId: string
  ficha: Ficha
  participantes: Participante[]
  aoFechar: () => void
  aoTrocar: () => void
}

const NPC = 'npc'

/** Só o mestre: passa a ficha para outro participante, ou a torna NPC. */
function ModalTrocarDono({ mesaId, ficha, participantes, aoFechar, aoTrocar }: ModalDonoProps) {
  const [dono, setDono] = useState<string>(ficha.donoId ?? NPC)
  const [salvando, setSalvando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const opcoes = [
    { value: NPC, label: 'NPC (só o mestre vê)' },
    ...participantes.map((p) => ({
      value: p.usuarioId,
      label: p.papel === 'MESTRE' ? `${p.nomeExibicao} (mestre)` : p.nomeExibicao,
    })),
  ]

  async function salvar() {
    setSalvando(true)
    setErro(null)
    try {
      await api.trocarDonoFicha(mesaId, ficha.id, dono === NPC ? null : dono)
      aoTrocar()
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível trocar o dono.')
      setSalvando(false)
    }
  }

  return (
    <Modal opened onClose={aoFechar} title={`Dono de ${ficha.nome}`} centered>
      <Stack gap="sm">
        <Select
          label="Quem controla esta ficha"
          description="O dono vê e edita a ficha; um NPC só aparece para o mestre."
          data={opcoes}
          value={dono}
          onChange={(v) => v && setDono(v)}
          allowDeselect={false}
        />
        {erro && <Alert color="vermelhao">{erro}</Alert>}
        <Group justify="flex-end">
          <Button variant="default" onClick={aoFechar}>
            Cancelar
          </Button>
          <Button loading={salvando} onClick={salvar} disabled={dono === (ficha.donoId ?? NPC)}>
            Salvar
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}
