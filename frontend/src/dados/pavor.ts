/** Faces do dado de pavor em passos (d4 < d6 < d8 < d10 < d12). */
export const FACES_DO_PAVOR = [4, 6, 8, 10, 12]

/** Faces do dado depois de descer `passos` passos (até d4). */
export function reduzirPavor(faces: number, passos: number): number {
  const i = FACES_DO_PAVOR.indexOf(faces)
  return i < 0 ? faces : FACES_DO_PAVOR[Math.max(0, i - passos)]
}

/** Controlar (descer passos) ou abraçar (virar dado bônus) o pavor, só neste teste. */
export interface EscolhaDoPavor {
  passos: number
  abracar: boolean
}

export const SEM_CONTROLE: EscolhaDoPavor = { passos: 0, abracar: false }
