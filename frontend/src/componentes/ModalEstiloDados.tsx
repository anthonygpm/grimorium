import { Alert, Button, Group, Modal, SimpleGrid, Stack, Text, UnstyledButton } from '@mantine/core'
import { useState } from 'react'

import { api, ErroApi, type EstiloDeDado, type Usuario } from '../api.ts'
import { DadoGirando } from '../dados/DadoGirando.tsx'
import { ESTILOS } from '../dados/estilos.ts'

interface Props {
  usuario: Usuario
  aoFechar: () => void
  aoSalvar: (usuario: Usuario) => void
}

/**
 * "Meus dados": cada pessoa escolhe o estilo dos seus dados. A mesa toda vê as rolagens
 * no estilo de quem rolou. O dado de pavor tem visual próprio e aparece só como prévia.
 */
export function ModalEstiloDados({ usuario, aoFechar, aoSalvar }: Props) {
  const [escolhido, setEscolhido] = useState<EstiloDeDado>(usuario.estiloDados ?? 'nanquim')
  const [girando, setGirando] = useState<EstiloDeDado | null>(null)
  const [salvando, setSalvando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)

  async function salvar() {
    setSalvando(true)
    setErro(null)
    try {
      aoSalvar(await api.definirEstiloDados(escolhido))
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível salvar o estilo.')
    } finally {
      setSalvando(false)
    }
  }

  return (
    <Modal opened onClose={aoFechar} title="Meus dados" size="lg" centered>
      <Stack gap="md">
        <Text size="sm" c="dimmed">
          Escolha como seus dados aparecem. Vale em todas as mesas, e todos veem suas rolagens nesse estilo.
        </Text>

        <SimpleGrid cols={{ base: 2, sm: 3 }} spacing="sm">
          {ESTILOS.map((opcao) => (
            <UnstyledButton
              key={opcao.valor}
              className="estilo-dado"
              data-escolhido={escolhido === opcao.valor || undefined}
              aria-pressed={escolhido === opcao.valor}
              onClick={() => {
                setEscolhido(opcao.valor)
                setGirando(opcao.valor)
              }}
            >
              <DadoGirando
                // Muda a chave para girar de novo a cada clique.
                key={girando === opcao.valor ? `${opcao.valor}-gira` : opcao.valor}
                lados={20}
                valor={20}
                estilo={opcao.valor}
                tamanho={96}
                animar={girando === opcao.valor}
                duracaoMs={900}
              />
              <Text size="sm" fw={600}>
                {opcao.nome}
              </Text>
              <Text size="xs" c="dimmed">
                {opcao.descricao}
              </Text>
            </UnstyledButton>
          ))}
        </SimpleGrid>

        <Group gap="sm" wrap="nowrap" className="estilo-pavor">
          <DadoGirando lados={6} valor={6} estilo="pavor" tamanho={64} animar={false} duracaoMs={900} />
          <Text size="xs" c="dimmed">
            O dado de pavor (Ordem Paranormal 2) tem um visual próprio, que não se escolhe: ele aparece assim para
            todos sempre que rola junto de um teste.
          </Text>
        </Group>

        {erro && <Alert color="vermelhao">{erro}</Alert>}

        <Group justify="flex-end">
          <Button variant="default" onClick={aoFechar}>
            Cancelar
          </Button>
          <Button loading={salvando} onClick={salvar} disabled={escolhido === usuario.estiloDados}>
            Salvar
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}
