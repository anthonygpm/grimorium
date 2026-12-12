import { useId } from 'react'

import { letraDe, semente, tintaDe, type Tinta } from './pigmentos.ts'

interface Props {
  nome: string
  /** NPCs usam carvão; sem isso, a tinta sai do nome. */
  tinta?: Tinta
  letra?: string
  className?: string
  /** "cobrir" preenche a área inteira e corta as sobras (capas e abertura). */
  ajuste?: 'conter' | 'cobrir'
  /** Foto do personagem: quando há, aparece no lugar da letra. */
  foto?: string | null
}

/**
 * Letra capitular iluminada: a inicial do nome em ouro sobre um fundo adamascado,
 * como nas iluminuras. Faz o papel de retrato do personagem e de capa da mesa.
 */
export function Capitular({ nome, tinta, letra, className, ajuste = 'conter', foto }: Props) {
  const id = useId()
  if (foto) {
    return (
      <img
        className={['capitular', 'capitular-foto', className].filter(Boolean).join(' ')}
        src={foto}
        alt=""
        loading="lazy"
        decoding="async"
      />
    )
  }
  const cor = tinta ?? tintaDe(nome)
  const desenho = (semente(nome) >>> 3) % 4
  const padrao = `malha-${id}`

  return (
    <svg
      className={['capitular', className].filter(Boolean).join(' ')}
      data-tinta={cor}
      viewBox="0 0 100 100"
      preserveAspectRatio={ajuste === 'cobrir' ? 'xMidYMid slice' : 'xMidYMid meet'}
      aria-hidden="true"
    >
      <defs>
        <pattern id={padrao} width="12.5" height="12.5" patternUnits="userSpaceOnUse" patternTransform={ajuste === 'cobrir' ? 'scale(0.6)' : undefined}>
          {desenho === 0 && (
            <>
              <path d="M0 6.25 6.25 0 12.5 6.25 6.25 12.5Z" />
              <circle className="cheio" cx="6.25" cy="6.25" r="1.1" />
            </>
          )}
          {desenho === 1 && (
            <>
              <path d="M0 0H12.5M0 0V12.5" />
              <path className="cheio" d="M6.25 3.4 7.2 5.3 9.1 6.25 7.2 7.2 6.25 9.1 5.3 7.2 3.4 6.25 5.3 5.3Z" />
            </>
          )}
          {desenho === 2 && (
            <>
              <path d="M0 0A6.25 6.25 0 0 0 12.5 0M0 12.5A6.25 6.25 0 0 1 12.5 12.5" />
              <circle className="cheio" cx="0" cy="6.25" r="1" />
              <circle className="cheio" cx="12.5" cy="6.25" r="1" />
            </>
          )}
          {desenho === 3 && (
            <>
              <path d="M0 0 12.5 12.5M12.5 0 0 12.5" />
              <circle className="cheio" cx="6.25" cy="0" r="1.2" />
              <circle className="cheio" cx="6.25" cy="12.5" r="1.2" />
            </>
          )}
        </pattern>
      </defs>
      <rect className="capitular-fundo" x="-100" y="-100" width="300" height="300" />
      <rect fill={`url(#${padrao})`} x="-100" y="-100" width="300" height="300" />
      <text x="50" y="50" dy="0.315em" textAnchor="middle">
        {letra ?? letraDe(nome)}
      </text>
    </svg>
  )
}
