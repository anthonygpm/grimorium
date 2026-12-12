import '@mantine/core/styles.css'
import '@fontsource-variable/grenze-gotisch'
import '@fontsource-variable/hanken-grotesk'
import './estilo/grimorio.css'

import { MantineProvider } from '@mantine/core'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'

import App from './App.tsx'
import { tema, variaveisDoTema } from './tema.ts'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <MantineProvider theme={tema} cssVariablesResolver={variaveisDoTema} forceColorScheme="dark">
      <App />
    </MantineProvider>
  </StrictMode>,
)
