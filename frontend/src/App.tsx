import { Center, Loader } from '@mantine/core'
import { useEffect, useState } from 'react'

import { api, type Usuario } from './api.ts'
import { TelaEntrada } from './telas/TelaEntrada.tsx'
import { TelaInicial } from './telas/TelaInicial.tsx'

type Sessao = { tipo: 'verificando' } | { tipo: 'anonimo' } | { tipo: 'logado'; usuario: Usuario }

export default function App() {
  const [sessao, setSessao] = useState<Sessao>({ tipo: 'verificando' })

  // Ao abrir o site, descobre se já existe sessão (cookie) válida.
  useEffect(() => {
    api
      .eu()
      .then((usuario) => setSessao({ tipo: 'logado', usuario }))
      .catch(() => setSessao({ tipo: 'anonimo' }))
  }, [])

  if (sessao.tipo === 'verificando') {
    return (
      <Center mih="100vh">
        <Loader />
      </Center>
    )
  }

  if (sessao.tipo === 'anonimo') {
    return <TelaEntrada aoEntrar={(usuario) => setSessao({ tipo: 'logado', usuario })} />
  }

  return <TelaInicial usuario={sessao.usuario} aoSair={() => setSessao({ tipo: 'anonimo' })} />
}
