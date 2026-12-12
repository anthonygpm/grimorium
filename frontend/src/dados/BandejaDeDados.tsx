import { useReducedMotion } from '@mantine/hooks'
import { useEffect, useRef, useState } from 'react'

import type { Rolagem } from '../api.ts'
import { DadoGirando } from './DadoGirando.tsx'
import { criticoDe, dadosNaMesa, pavorDe, rotuloDoCritico } from './rolagem.ts'

interface Props {
  rolagem: Rolagem | null
  /** true quando a rolagem acabou de acontecer: os dados giram antes de mostrar o total. */
  animar: boolean
  aoPousar?: (rolagemId: string) => void
  compacta?: boolean
}

const DURACAO_MS = 1300
const ENTRE_DADOS_MS = 70
const MAXIMO_DE_DADOS = 8

function tamanhoDoDado(quantidade: number, compacta: boolean): number {
  if (compacta) {
    return quantidade === 1 ? 84 : quantidade === 2 ? 64 : 44
  }
  if (quantidade === 1) {
    return 168
  }
  if (quantidade === 2) {
    return 136
  }
  return quantidade <= 4 ? 88 : 70
}

/** Onde os dados caem. O último resultado fica à mostra até a próxima rolagem. */
export function BandejaDeDados({ rolagem, animar, aoPousar, compacta = false }: Props) {
  const semMovimento = useReducedMotion()
  const girar = animar && !semMovimento
  const [pousadaId, setPousadaId] = useState<string | null>(null)
  const avisar = useRef(aoPousar)

  useEffect(() => {
    avisar.current = aoPousar
  }, [aoPousar])

  const dados = rolagem ? dadosNaMesa(rolagem) : []
  const visiveis = dados.slice(0, compacta ? 4 : MAXIMO_DE_DADOS)
  const espera = girar ? DURACAO_MS + (visiveis.length - 1) * ENTRE_DADOS_MS : 0
  const id = rolagem?.id ?? null

  useEffect(() => {
    if (!id) {
      return
    }
    // Temporizador, e não a animação: a aba pode estar em segundo plano durante a sessão.
    const temporizador = window.setTimeout(() => {
      setPousadaId(id)
      avisar.current?.(id)
    }, espera)
    return () => window.clearTimeout(temporizador)
  }, [id, espera])

  if (!rolagem) {
    return (
      <div className="bandeja" data-vazia>
        <p>Role um dado e o resultado cai aqui, ao vivo para a mesa toda.</p>
      </div>
    )
  }

  const pousou = !girar || pousadaId === rolagem.id
  const critico = pousou ? criticoDe(rolagem) : null
  const estilo = rolagem.autorEstiloDados ?? 'nanquim'
  const pavor = pousou ? pavorDe(rolagem) : null
  const tamanho = tamanhoDoDado(visiveis.length, compacta)

  return (
    <div className="bandeja" data-compacta={compacta || undefined} data-critico={critico ?? undefined}>
      <div className="bandeja-dados">
        {visiveis.map((dado, i) => (
          <DadoGirando
            key={`${rolagem.id}-${i}`}
            lados={dado.lados}
            valor={dado.valor}
            estilo={dado.pavor ? 'pavor' : estilo}
            destaque={
              critico && !dado.pavor && (rolagem.critico ? true : !dado.descartado && dado.lados === 20)
                ? critico
                : undefined
            }
            tamanho={tamanho}
            animar={girar && !pousou}
            atrasoMs={i * ENTRE_DADOS_MS}
            duracaoMs={DURACAO_MS}
            descartado={dado.descartado && pousou}
          />
        ))}
        {dados.length > visiveis.length && <span className="bandeja-resto">+{dados.length - visiveis.length}</span>}
      </div>
      <div className="bandeja-legenda">
        <div className="bandeja-quem">
          <strong>{rolagem.autorNome}</strong>
          <span>{rolagem.rotulo ?? rolagem.expressao}</span>
          {critico && <span className="bandeja-critico">{rotuloDoCritico(rolagem, critico)}</span>}
          {pavor && (
            <span className="bandeja-pavor">
              {pavor.abracado
                ? `Pavor abraçado: +${pavor.valor} no teste`
                : pavor.anulouTudo
                  ? `Pavor ${pavor.valor} anulou tudo`
                  : pavor.anulados > 0
                    ? `Pavor ${pavor.valor} anulou ${pavor.anulados === 1 ? '1 dado' : `${pavor.anulados} dados`}`
                    : `Pavor ${pavor.valor} não anulou nada`}
              {pavor.passos > 0 && ` (controlado para d${pavor.lados})`}
              {pavor.venceu && '. O medo passa!'}
            </span>
          )}
        </div>
        <output className="bandeja-total" data-pousou={pousou || undefined}>
          {pousou ? rolagem.total : <span className="visually-hidden">Rolando</span>}
        </output>
      </div>
    </div>
  )
}
