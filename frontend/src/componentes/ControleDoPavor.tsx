import { SegmentedControl, Text } from '@mantine/core'

import type { DadoDePavorSistema } from '../api.ts'
import { type EscolhaDoPavor, FACES_DO_PAVOR, reduzirPavor } from '../dados/pavor.ts'

interface Props {
  faces: number
  regra: DadoDePavorSistema
  /** Quanto do recurso (ex.: PD) a ficha tem agora; null se não souber. */
  disponivel: number | null
  escolha: EscolhaDoPavor
  aoEscolher: (escolha: EscolhaDoPavor) => void
}

/**
 * Antes do teste: rolar com o dado de pavor como está, gastar o recurso para descer passos
 * (Controlar o Pavor) ou para converter o dado em dado bônus (Abraçar o Pavor).
 */
export function ControleDoPavor({ faces, regra, disponivel, escolha, aoEscolher }: Props) {
  const recurso = regra.recurso
  if (!recurso) {
    return null
  }
  const sigla = recurso.toUpperCase()
  const custoPasso = regra.custoControlar ?? 1
  const custoAbracar = regra.custoAbracar ?? 5
  const passosPossiveis = Math.max(0, FACES_DO_PAVOR.indexOf(faces))
  const cabe = (custo: number) => disponivel === null || custo <= disponivel

  const opcoes = [
    { value: 'p0', label: `Com d${faces}` },
    ...Array.from({ length: passosPossiveis }, (_, i) => {
      const passos = i + 1
      const custo = passos * custoPasso
      return {
        value: `p${passos}`,
        label: `d${reduzirPavor(faces, passos)} · ${custo} ${sigla}`,
        disabled: !cabe(custo),
      }
    }),
    { value: 'abracar', label: `Bônus · ${custoAbracar} ${sigla}`, disabled: !cabe(custoAbracar) },
  ]
  const valor = escolha.abracar ? 'abracar' : `p${escolha.passos}`

  return (
    <div className="controle-pavor">
      <Text size="xs" fw={600}>
        Dado de pavor
        {disponivel !== null && (
          <Text span size="xs" c="dimmed" fw={400}>
            {' '}
            · {disponivel} {sigla} disponíveis
          </Text>
        )}
      </Text>
      <SegmentedControl
        size="xs"
        fullWidth
        color="vermelhao"
        data={opcoes}
        value={valor}
        onChange={(v) =>
          aoEscolher(v === 'abracar' ? { passos: 0, abracar: true } : { passos: Number(v.slice(1)), abracar: false })
        }
        aria-label="Controlar ou abraçar o pavor neste teste"
      />
      <Text size="xs" c="dimmed">
        {escolha.abracar
          ? `Abraçar o pavor: o d${faces} soma ao teste em vez de anular. Gasta ${custoAbracar} ${sigla}.`
          : escolha.passos > 0
            ? `Controlar o pavor: rola d${reduzirPavor(faces, escolha.passos)} só neste teste. Gasta ${escolha.passos * custoPasso} ${sigla}.`
            : 'O dado de pavor anula os dados do teste menores que ele. Tirar 1 encerra o medo.'}
      </Text>
    </div>
  )
}
