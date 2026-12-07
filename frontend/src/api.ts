// Tipos escritos à mão por enquanto. No PR de login, passam a ser gerados
// a partir do contrato OpenAPI do back-end (/api/docs).
export interface StatusResponse {
  aplicacao: string
  bancoDisponivel: boolean
  horario: string
}

export async function buscarStatus(): Promise<StatusResponse> {
  const resposta = await fetch('/api/status')
  if (!resposta.ok) {
    throw new Error(`API respondeu ${resposta.status}`)
  }
  return resposta.json()
}
