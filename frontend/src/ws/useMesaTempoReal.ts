import { useEffect, useRef, useState } from 'react'

import { ClienteStomp, type EventoDaMesa, type StatusConexao } from './stomp.ts'

/**
 * Conecta no tópico público e na fila pessoal de uma mesa, mantendo as assinaturas
 * ativas mesmo após quedas momentâneas de rede.
 */
export function useMesaTempoReal(
  mesaId: string,
  aoReceberEvento?: (evento: EventoDaMesa) => void,
): StatusConexao {
  const [status, setStatus] = useState<StatusConexao>('conectando')
  const callbackRef = useRef(aoReceberEvento)

  useEffect(() => {
    callbackRef.current = aoReceberEvento
  }, [aoReceberEvento])

  useEffect(() => {
    const cliente = new ClienteStomp()
    const pararStatus = cliente.aoMudarStatus(setStatus)
    const encaminhar = (evento: EventoDaMesa) => {
      callbackRef.current?.(evento)
    }
    const cancelarTopico = cliente.assinar(`/topic/mesas/${mesaId}`, encaminhar)
    const cancelarFilaPessoal = cliente.assinar(`/user/queue/mesas/${mesaId}`, encaminhar)
    cliente.conectar()

    return () => {
      cancelarTopico()
      cancelarFilaPessoal()
      pararStatus()
      cliente.desconectar()
    }
  }, [mesaId])

  return status
}
