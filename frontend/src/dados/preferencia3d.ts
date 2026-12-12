import { useSyncExternalStore } from 'react'

/**
 * Dados em 3D ou no desenho 2D. Fica no navegador (e não na conta) porque depende do
 * computador: num PC mais fraco dá para voltar ao 2D sem mudar nada nos outros.
 */

const CHAVE = 'grimorium.dados-3d'
const EVENTO = 'grimorium:dados-3d'

let webgl: boolean | null = null

/** O navegador desenha WebGL? Sem ele, os dados ficam sempre em 2D. */
export function temWebGL(): boolean {
  if (webgl === null) {
    try {
      const canvas = document.createElement('canvas')
      webgl = Boolean(canvas.getContext('webgl2') ?? canvas.getContext('webgl'))
    } catch {
      webgl = false
    }
  }
  return webgl
}

function lerPreferencia(): boolean {
  try {
    return window.localStorage.getItem(CHAVE) !== '2d'
  } catch {
    return true
  }
}

export function definirDados3D(ativo: boolean) {
  try {
    window.localStorage.setItem(CHAVE, ativo ? '3d' : '2d')
  } catch {
    // Sem armazenamento (modo privado em alguns navegadores): vale só até recarregar.
  }
  memoria = ativo
  window.dispatchEvent(new Event(EVENTO))
}

let memoria: boolean | null = null

function assinar(avisar: () => void) {
  window.addEventListener(EVENTO, avisar)
  window.addEventListener('storage', avisar)
  return () => {
    window.removeEventListener(EVENTO, avisar)
    window.removeEventListener('storage', avisar)
  }
}

/** [quer 3D, pode 3D]: a escolha da pessoa e se o navegador aguenta. */
export function useDados3D(): { escolhido: boolean; disponivel: boolean } {
  const escolhido = useSyncExternalStore(assinar, () => memoria ?? lerPreferencia())
  return { escolhido, disponivel: temWebGL() }
}
