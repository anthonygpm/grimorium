import { Center, Loader } from '@mantine/core'
import { useEffect, useState } from 'react'

import { api, ErroApi, EVENTO_SESSAO_EXPIRADA, type Usuario } from './api.ts'
import { TelaEntrada } from './telas/TelaEntrada.tsx'
import { TelaInicial } from './telas/TelaInicial.tsx'

type Sessao = { tipo: 'verificando' } | { tipo: 'anonimo' } | { tipo: 'logado'; usuario: Usuario }

const CHAVE_CONVITE_PENDENTE = 'grimorium:convitePendente'

function obterConviteInicial(): string | null {
  const params = new URLSearchParams(window.location.search)
  const tokenUrl = params.get('convite')?.trim()
  if (tokenUrl) {
    sessionStorage.setItem(CHAVE_CONVITE_PENDENTE, tokenUrl)
    params.delete('convite')
    const busca = params.toString()
    const novaUrl = window.location.pathname + (busca ? `?${busca}` : '') + window.location.hash
    window.history.replaceState(null, '', novaUrl)
    return tokenUrl
  }
  return sessionStorage.getItem(CHAVE_CONVITE_PENDENTE)
}

export default function App() {
  const [sessao, setSessao] = useState<Sessao>({ tipo: 'verificando' })
  const [convitePendente, setConvitePendente] = useState<string | null>(() => obterConviteInicial())
  const [mesaAbertaPorConvite, setMesaAbertaPorConvite] = useState<string | null>(null)
  const [erroConvite, setErroConvite] = useState<string | null>(null)

  const [sessaoExpirou, setSessaoExpirou] = useState(false)

  // Se a sessão cair no meio do uso, volta para a tela de entrada com um aviso.
  useEffect(() => {
    const aoExpirar = () => {
      setSessaoExpirou(true)
      setMesaAbertaPorConvite(null)
      setSessao({ tipo: 'anonimo' })
    }
    window.addEventListener(EVENTO_SESSAO_EXPIRADA, aoExpirar)
    return () => window.removeEventListener(EVENTO_SESSAO_EXPIRADA, aoExpirar)
  }, [])

  // Ao abrir o site, descobre se já existe sessão (cookie) válida.
  useEffect(() => {
    api
      .eu()
      .then((usuario) => setSessao({ tipo: 'logado', usuario }))
      .catch(() => setSessao({ tipo: 'anonimo' }))
  }, [])

  // Assim que houver um usuário logado e um convite pendente, entra automaticamente na mesa.
  useEffect(() => {
    if (sessao.tipo !== 'logado' || !convitePendente) {
      return
    }
    let ativo = true
    api
      .entrarPorConvite(convitePendente)
      .then((mesa) => {
        if (ativo) {
          setMesaAbertaPorConvite(mesa.id)
          setErroConvite(null)
        }
      })
      .catch((e) => {
        if (ativo) {
          setErroConvite(e instanceof ErroApi ? e.message : 'Não foi possível entrar na mesa pelo convite.')
        }
      })
      .finally(() => {
        sessionStorage.removeItem(CHAVE_CONVITE_PENDENTE)
        if (ativo) {
          setConvitePendente(null)
        }
      })
    return () => {
      ativo = false
    }
  }, [sessao, convitePendente])

  if (sessao.tipo === 'verificando' || (sessao.tipo === 'logado' && convitePendente !== null)) {
    return (
      <Center mih="100dvh">
        <Loader />
      </Center>
    )
  }

  if (sessao.tipo === 'anonimo') {
    return (
      <TelaEntrada
        conviteToken={convitePendente}
        sessaoExpirou={sessaoExpirou}
        aoEntrar={(usuario) => {
          setSessaoExpirou(false)
          setSessao({ tipo: 'logado', usuario })
        }}
      />
    )
  }

  return (
    <TelaInicial
      usuario={sessao.usuario}
      mesaInicialId={mesaAbertaPorConvite}
      erroConvite={erroConvite}
      aoLimparErroConvite={() => setErroConvite(null)}
      aoAtualizarUsuario={(usuario) => setSessao({ tipo: 'logado', usuario })}
      aoSair={() => {
        setMesaAbertaPorConvite(null)
        setErroConvite(null)
        setSessao({ tipo: 'anonimo' })
      }}
    />
  )
}
