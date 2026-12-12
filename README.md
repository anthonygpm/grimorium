# Grimorium

Plataforma web para mesas de RPG, feita para jogar junto com o Tabletop Simulator. O site calcula as fichas, mostra a vida e os recursos de todos em tempo real e guarda o histórico de rolagens; o tabuleiro continua no TTS.

**Site:** https://grimorium-jbqn.onrender.com (Render + Neon, veja [Deploy](docs/deploy.md)). O primeiro acesso depois de um tempo parado leva de 1 a 2 minutos, enquanto o servidor acorda.

## O que o site faz

| Área | Funcionalidades |
| --- | --- |
| Contas | Cadastro com e-mail e senha ou login com Discord. Contas com o mesmo e-mail verificado se unem |
| Mesas | Qualquer usuário cria a sua mesa e é o mestre dela. Jogadores entram por link de convite |
| Sistemas | D&D 5e (SRD 5.1) vem com o site. Outros sistemas são importados em JSON na aba **Sistemas**, por qualquer usuário, e ficam disponíveis para todos. Só quem importou atualiza ou arquiva |
| Fichas | Valores calculados por fórmulas do sistema (modificadores, perícias, PV máximo, recursos). As regras avisam, nunca bloqueiam |
| Mesa ao vivo | PV, PV temporário e recursos de cada personagem, com encontro (iniciativa, rodadas e turnos), tudo atualizado em tempo real |
| Rolagens | Expressões livres (`2d6+3`), vantagem e desvantagem, rolagem direto da ficha (inclusive sistemas de "dado + dado", como Ordem Paranormal 2), rolagens secretas do mestre e registro manual das rolagens feitas no TTS. Dado 3D e histórico da mesa |
| Histórico das fichas | O mestre vê quem mudou o quê em cada ficha: valores, PV, recursos e ajustes feitos por atualização de sistema |

## Estrutura

| Pasta | Conteúdo |
| --- | --- |
| `backend/` | API em Spring Boot 4 (Java 21, Maven): PostgreSQL com Flyway, Spring Security (sessão e OAuth2 do Discord), WebSocket/STOMP para o tempo real, EvalEx para as fórmulas dos sistemas e OpenAPI |
| `frontend/` | React 19 + TypeScript + Vite + Mantine. Em produção, o front é compilado para dentro do JAR e servido pelo próprio Spring |
| `docs/` | Documentação (lista abaixo) |
| `Dockerfile`, `render.yaml` | Imagem única de produção e o Blueprint do Render |
| `compose.yaml` | PostgreSQL para desenvolvimento local |
| `.github/workflows/` | CI (`backend`, `frontend`, `imagem`) e backup diário do banco |

## Documentação

- [Formato de definição de sistema](docs/formato-sistema.md): como descrever um sistema de RPG em JSON, incluindo rolagens declaradas e a importação pelo site
- [Chaves calculadas do D&D 5e](docs/chaves-dnd5e.md): o que a ficha de D&D calcula e com que nome
- [Deploy no Render + Neon](docs/deploy.md): servidor e banco gratuitos, deploy automático, backup diário criptografado e login com Discord em produção

## Rodando localmente

Pré-requisitos: Java 21, Maven, Node 22+ e Docker.

```bash
# 1. Banco de dados
cp .env.example .env
docker compose up -d

# 2. Back-end (http://localhost:8080)
cd backend
mvn spring-boot:run

# 3. Front-end (http://localhost:5173), em outro terminal
cd frontend
npm install
npm run dev
```

O Vite repassa `/api`, `/ws` e o login do Discord para o back-end, então o site abre em `http://localhost:5173`.

| Endereço | O que é |
| --- | --- |
| `http://localhost:8080/api/status` | Status da API e do banco |
| `http://localhost:8080/actuator/health` | Health check |
| `http://localhost:8080/api/docs` | Contrato OpenAPI (JSON) |
| `http://localhost:8080/api/docs/ui` | Swagger UI |

## Login

- **E-mail e senha:** funciona sem configuração.
- **Discord (opcional):** desligado até haver credenciais.
  1. Crie uma aplicação em https://discord.com/developers/applications.
  2. Em *OAuth2*, adicione o redirect `http://localhost:5173/login/oauth2/code/discord`.
  3. No `.env`, preencha `DISCORD_CLIENT_ID` e `DISCORD_CLIENT_SECRET`.
  4. Rode o back-end com o perfil `discord`:
     ```bash
     set -a; source ../.env; set +a
     mvn spring-boot:run -Dspring-boot.run.profiles=discord
     ```
  O botão "Entrar com Discord" aparece sozinho quando o perfil está ativo. Para produção, veja a seção 4 de [docs/deploy.md](docs/deploy.md).

A sessão fica num cookie HttpOnly (`SameSite=Lax`); o front nunca guarda token.

## Testes

- **Back-end:** os testes sobem a aplicação contra um PostgreSQL real. Rode `docker compose up -d` antes de `mvn verify`.
- **Front-end:** `npm run lint` e `npm run build`.

No CI, o GitHub Actions sobe o banco sozinho (PostgreSQL 18, a mesma versão da produção; o `compose.yaml` local ainda usa a 17).

## Como contribuir

- **Pull requests:** toda mudança entra por PR na `main`, com 1 aprovação e os checks `backend` e `frontend` verdes, com a branch atualizada.
- **Deploy:** cada merge na `main` vai para o ar sozinho, depois que o CI daquele commit passa.
- **Migrations:** a numeração do Flyway (`V13__...`) segue a ordem de merge. Se outro PR entrar antes com o mesmo número, renumere a sua antes do merge.
- **Conteúdo com direitos autorais:** não entra no repositório. Livros de sistema, como Ordem Paranormal, são importados direto no site do grupo pela aba **Sistemas**.
- **Fórmulas de sistema:** são avaliadas só pelo EvalEx, com uma lista fechada de funções. Nunca use SpEL nem outro avaliador genérico para o que vem do usuário.

## Créditos

O sistema D&D 5e embutido contém material do System Reference Document 5.1 (SRD 5.1) da Wizards of the Coast LLC, disponível em https://dnd.wizards.com/resources/systems-reference-document e licenciado sob a [Creative Commons Attribution 4.0 International](https://creativecommons.org/licenses/by/4.0/legalcode).
