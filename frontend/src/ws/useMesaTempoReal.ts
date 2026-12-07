import { useEffect, useRef, useState } from 'react'

import { ClienteStomp, type EventoDaMesa, type StatusConexao } from './stomp.ts'

/**
 * Conecta no tópico em tempo real de uma mesa e mantém a assinatura ativa
 * mesmo após quedas momentâneas de rede.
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
    const cancelarAssinatura = cliente.assinar(`/topic/mesas/${mesaId}`, (evento) => {
      callbackRef.current?.(evento)
    })
    cliente.conectar()

    return () => {
      cancelarAssinatura()
      pararStatus()
      cliente.desconectar()
    }
  }, [mesaId])

  return status
}
