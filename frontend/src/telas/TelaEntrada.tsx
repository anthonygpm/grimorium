import {
  Alert,
  Button,
  Divider,
  PasswordInput,
  Stack,
  Tabs,
  Text,
  TextInput,
} from '@mantine/core'
import { isEmail, hasLength, useForm } from '@mantine/form'
import { useEffect, useState } from 'react'

import { api, ErroApi, rotuloSistema, URL_LOGIN_DISCORD, type ConvitePublico, type Usuario } from '../api.ts'
import { Capitular } from '../componentes/Capitular.tsx'

interface Props {
  aoEntrar: (usuario: Usuario) => void
  conviteToken?: string | null
  /** A sessão caiu no meio do uso: avisa antes do formulário. */
  sessaoExpirou?: boolean
}

export function TelaEntrada({ aoEntrar, conviteToken, sessaoExpirou = false }: Props) {
  const [discordDisponivel, setDiscordDisponivel] = useState(false)
  const [convite, setConvite] = useState<ConvitePublico | null>(null)
  const [erroConvite, setErroConvite] = useState<string | null>(null)
  const erroDiscord = new URLSearchParams(window.location.search).get('erroLogin') === 'discord'

  useEffect(() => {
    api.provedores().then((p) => setDiscordDisponivel(p.discord)).catch(() => setDiscordDisponivel(false))
  }, [])

  useEffect(() => {
    if (!conviteToken) {
      setConvite(null)
      setErroConvite(null)
      return
    }
    let ativo = true
    api
      .verConvitePublico(conviteToken)
      .then((dados) => {
        if (ativo) {
          setConvite(dados)
          setErroConvite(null)
        }
      })
      .catch((e) => {
        if (ativo) {
          setConvite(null)
          setErroConvite(e instanceof ErroApi ? e.message : 'Este link de convite é inválido ou foi revogado.')
        }
      })
    return () => {
      ativo = false
    }
  }, [conviteToken])

  return (
    <main className="entrada">
      <Capitular nome="Grimorium" letra="G" tinta="lapis" ajuste="cobrir" className="entrada-capitular" />
      <div className="entrada-texto">
        <h1 className="entrada-nome" aria-label="Grimorium">
          <span aria-hidden="true">rimorium</span>
        </h1>
        <p className="entrada-frase">Fichas, vida e rolagens da sua mesa de RPG.</p>

        <Stack gap="md" className="entrada-acesso">
          {convite && (
            <Alert color="ouro" title={`Convite para a mesa “${convite.mesaNome}”`}>
              Entre ou crie sua conta para participar ({rotuloSistema(convite.sistema)}).
            </Alert>
          )}

          {sessaoExpirou && (
            <Alert color="ouro" title="Sua sessão expirou">
              Entre de novo para continuar de onde parou.
            </Alert>
          )}
          {erroConvite && (
            <Alert color="vermelhao" title="Convite indisponível">
              {erroConvite}
            </Alert>
          )}

          {erroDiscord && (
            <Alert color="vermelhao" title="Não foi possível entrar com o Discord">
              Tente de novo ou use e-mail e senha.
            </Alert>
          )}

          {discordDisponivel && (
            <>
              <Button component="a" href={URL_LOGIN_DISCORD} color="lapis" fullWidth>
                Entrar com Discord
              </Button>
              <Divider label="ou com e-mail" labelPosition="center" />
            </>
          )}

          <Tabs defaultValue="entrar">
            <Tabs.List grow>
              <Tabs.Tab value="entrar">Entrar</Tabs.Tab>
              <Tabs.Tab value="criar">Criar conta</Tabs.Tab>
            </Tabs.List>
            <Tabs.Panel value="entrar" pt="md">
              <FormEntrar aoEntrar={aoEntrar} />
            </Tabs.Panel>
            <Tabs.Panel value="criar" pt="md">
              <FormCriarConta aoEntrar={aoEntrar} />
            </Tabs.Panel>
          </Tabs>
        </Stack>
      </div>
    </main>
  )
}

function FormEntrar({ aoEntrar }: Props) {
  const [erro, setErro] = useState<string | null>(null)
  const [enviando, setEnviando] = useState(false)
  const form = useForm({
    initialValues: { email: '', senha: '' },
    validate: {
      email: isEmail('E-mail inválido'),
      senha: hasLength({ min: 1 }, 'Informe a senha'),
    },
  })

  const enviar = form.onSubmit(async (valores) => {
    setErro(null)
    setEnviando(true)
    try {
      aoEntrar(await api.entrar(valores))
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível conectar à API.')
    } finally {
      setEnviando(false)
    }
  })

  return (
    <form onSubmit={enviar}>
      <Stack gap="sm">
        <TextInput label="E-mail" autoComplete="email" {...form.getInputProps('email')} />
        <PasswordInput label="Senha" autoComplete="current-password" {...form.getInputProps('senha')} />
        {erro && <Text c="vermelhao" size="sm">{erro}</Text>}
        <Button type="submit" loading={enviando}>Entrar</Button>
      </Stack>
    </form>
  )
}

function FormCriarConta({ aoEntrar }: Props) {
  const [erro, setErro] = useState<string | null>(null)
  const [enviando, setEnviando] = useState(false)
  const form = useForm({
    initialValues: { nomeExibicao: '', email: '', senha: '' },
    validate: {
      nomeExibicao: hasLength({ min: 2, max: 40 }, 'Entre 2 e 40 caracteres'),
      email: isEmail('E-mail inválido'),
      senha: hasLength({ min: 8, max: 72 }, 'Mínimo de 8 caracteres'),
    },
  })

  const enviar = form.onSubmit(async (valores) => {
    setErro(null)
    setEnviando(true)
    try {
      aoEntrar(await api.cadastrar(valores))
    } catch (e) {
      if (e instanceof ErroApi) {
        form.setErrors(e.campos)
        setErro(e.message)
      } else {
        setErro('Não foi possível conectar à API.')
      }
    } finally {
      setEnviando(false)
    }
  })

  return (
    <form onSubmit={enviar}>
      <Stack gap="sm">
        <TextInput label="Nome na mesa" placeholder="Como os outros vão te ver" {...form.getInputProps('nomeExibicao')} />
        <TextInput label="E-mail" autoComplete="email" {...form.getInputProps('email')} />
        <PasswordInput label="Senha" autoComplete="new-password" {...form.getInputProps('senha')} />
        {erro && <Text c="vermelhao" size="sm">{erro}</Text>}
        <Button type="submit" loading={enviando}>Criar conta</Button>
      </Stack>
    </form>
  )
}
