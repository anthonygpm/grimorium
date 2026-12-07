import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// Em desenvolvimento, as rotas do back-end são repassadas ao Spring Boot.
// O cabeçalho Host original (localhost:5173) é mantido, para o login com Discord
// voltar para o endereço do front.
const backend = 'http://localhost:8080'

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': backend,
      '/actuator': backend,
      '/oauth2': backend,
      '/login/oauth2': backend,
      '/ws': {
        target: backend,
        ws: true,
      },
    },
  },
})
