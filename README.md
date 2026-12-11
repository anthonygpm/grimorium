# Grimorium

Plataforma web para mesas de RPG: fichas calculadas automaticamente, vida e recursos em tempo real e histórico de rolagens, para jogar junto com o Tabletop Simulator.

Sistemas iniciais: D&D 5e e Ordem Paranormal. Novos sistemas podem ser cadastrados por qualquer mestre.

> Projeto em desenvolvimento.

## Estrutura

| Pasta | Conteúdo |
| --- | --- |
| `backend/` | API em Spring Boot 4 (Java 21, Maven), PostgreSQL, Flyway, OpenAPI |
| `frontend/` | React + TypeScript + Vite + Mantine |
| `compose.yaml` | PostgreSQL para desenvolvimento local |

## Documentação

- [Deploy no Render + Neon](docs/deploy.md): servidor e banco gratuitos, deploy automático e backup diário
- [Chaves calculadas do D&D 5e](docs/chaves-dnd5e.md): contrato `FichaCalculada` entre as trilhas
- [Formato de definição de sistema](docs/formato-sistema.md): como descrever um sistema de RPG em JSON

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

A tela inicial mostra se a API e o banco estão no ar.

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
  O botão "Entrar com Discord" aparece sozinho quando o perfil está ativo.

A sessão fica num cookie HttpOnly (`SameSite=Lax`); o front nunca guarda token.

## Testes

Os testes do back-end sobem a aplicação contra um PostgreSQL real, então rode `docker compose up -d` antes de `mvn verify`. No CI, o GitHub Actions sobe o banco sozinho.

## Créditos

O sistema D&D 5e embutido contém material do System Reference Document 5.1 (SRD 5.1) da Wizards of the Coast LLC, disponível em https://dnd.wizards.com/resources/systems-reference-document e licenciado sob a [Creative Commons Attribution 4.0 International](https://creativecommons.org/licenses/by/4.0/legalcode).
