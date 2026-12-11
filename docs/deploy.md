# Deploy: Render (servidor) + Neon (banco)

O Grimorium roda de graça com duas contas, as duas criadas com login do GitHub:

| Peça | Onde | O que faz |
| --- | --- | --- |
| Servidor | **Render** (plano free) | Uma imagem só com o front e o back (`Dockerfile`). Publica sozinho a cada merge na `main` **depois que o CI passa** (`render.yaml`). |
| Banco | **Neon** (plano free) | PostgreSQL 18 que não expira. Desliga quando ninguém usa e acorda sozinho. |
| Backup | **GitHub Actions** | `pg_dump` diário, **criptografado**, guardado por 7 dias (`.github/workflows/backup.yml`). |

Tempo estimado: 30 minutos na primeira vez.

## Limites do plano gratuito (o que esperar)

| Limite | Na prática |
| --- | --- |
| O servidor do Render dorme depois de 15 min sem uso | O primeiro acesso de cada sessão espera de 1 a 2 minutos o Spring subir. **Abra o site uns minutos antes de começar.** Durante a sessão, o tempo real (WebSocket) mantém o servidor acordado. |
| Servidor com 512 MB e CPU pequena | Suficiente para o grupo; a imagem já vem ajustada para isso. |
| Neon: 1 GB e 100 horas de processamento por mês | O banco só conta tempo enquanto o site está em uso: uma sessão de 4 h gasta cerca de 1 hora das 100. |

## 1. Banco no Neon

1. Crie a conta em [neon.com](https://neon.com) (pode entrar com o GitHub).
2. Crie um projeto:
   - **Nome:** `grimorium`
   - **Postgres:** 18 (o padrão do Neon; se escolher outra versão, ajuste a imagem `postgres:` em `.github/workflows/backup.yml`)
   - **Região:** **AWS US East (N. Virginia)**, a mesma região do servidor no Render, para as consultas serem rápidas.
3. Em **Connect**, desligue **Connection pooling** (o Flyway, que cria as tabelas, precisa da conexão direta) e copie a connection string. Ela tem este formato:
   ```
   postgresql://USUARIO:SENHA@ep-xxxx.us-east-1.aws.neon.tech/neondb?sslmode=require
   ```
4. Separe as três partes, que vão para o Render:

   | Variável | Valor |
   | --- | --- |
   | `DB_URL` | `jdbc:postgresql://ep-xxxx.us-east-1.aws.neon.tech/neondb?sslmode=require` (troque `postgresql://USUARIO:SENHA@` por `jdbc:postgresql://`) |
   | `DB_USER` | o `USUARIO` |
   | `DB_PASSWORD` | a `SENHA` |

## 2. Servidor no Render

1. Crie a conta em [render.com](https://render.com) entrando com o GitHub e autorize o acesso ao repositório `grimorium`.
2. **New → Blueprint**, escolha o repositório `anthonygpm/grimorium`. O Render lê o `render.yaml`.
3. Preencha `DB_URL`, `DB_USER` e `DB_PASSWORD` com os valores do passo 1.4 e clique em **Apply**.
4. A primeira compilação leva uns 10 minutos. No fim, o endereço aparece no topo do serviço: `https://grimorium.onrender.com` (ou com um sufixo, se o nome já estiver em uso).
5. Abra o endereço, crie a sua conta e uma mesa. As tabelas são criadas sozinhas no primeiro start.

Daqui para frente, **todo merge na `main` publica sozinho**, mas só depois que o CI daquele commit passa.

## 3. Backup diário

1. Gere uma senha longa para os backups e **guarde num gerenciador de senhas** (sem ela, o backup não abre):
   ```bash
   openssl rand -base64 32
   ```
2. No GitHub, em *Settings → Secrets and variables → Actions → New repository secret*:

   | Nome | Valor |
   | --- | --- |
   | `BACKUP_BANCO_URL` | a connection string do Neon **no formato original** (`postgresql://USUARIO:SENHA@...`) |
   | `BACKUP_SENHA` | a senha do passo 1 |

3. Teste em *Actions → Backup do banco → Run workflow*. O arquivo aparece em *Artifacts* na execução.

O repositório é público, então os artefatos podem ser baixados por qualquer pessoa: **é por isso que o backup é criptografado** (AES-256) antes de subir.

### Restaurar um backup

1. Baixe o artefato da execução desejada em *Actions → Backup do banco* e descompacte o `.zip`.
2. No Neon, crie um banco vazio para receber os dados (ou use um *branch* novo do projeto).
3. Restaure:
   ```bash
   gpg --decrypt grimorium-AAAA-MM-DD.sql.gz.gpg | gunzip | psql "postgresql://USUARIO:SENHA@HOST/BANCO?sslmode=require"
   ```
4. Aponte o `DB_URL` do Render para esse banco, se for o caso, e reinicie o serviço.

O Neon também guarda um histórico curto do banco e permite voltar no tempo pelo painel (*Restore*). O backup do GitHub cobre os 7 dias completos.

## 4. Login com Discord (quando quiser ligar)

1. Em [discord.com/developers/applications](https://discord.com/developers/applications), crie um app. Em *OAuth2*, adicione o redirect:
   `https://grimorium.onrender.com/login/oauth2/code/discord` (com o seu endereço do Render)
2. No Render, em *Environment* do serviço:
   - `SPRING_PROFILES_ACTIVE` = `render,discord`
   - `DISCORD_CLIENT_ID` e `DISCORD_CLIENT_SECRET` = as chaves do app
3. Salve; o Render reinicia o serviço com o login do Discord ligado.

## Problemas comuns

| Sintoma | Causa provável |
| --- | --- |
| Deploy falha com erro de conexão ao banco | `DB_URL` sem `jdbc:` no começo, ou com usuário e senha dentro da URL |
| Deploy falha em `Flyway` | *Connection pooling* do Neon ligado: use a conexão direta (host sem `-pooler`) |
| Site demora para abrir | O servidor estava dormindo; espere 1 a 2 minutos |
| Login funciona, mas a mesa não atualiza ao vivo | Recarregue a página; se continuar, confira os logs do serviço no Render |
| Backup pulado | Segredos `BACKUP_BANCO_URL` / `BACKUP_SENHA` não cadastrados |

## Hipóteses descartadas

| Opção | Por que não |
| --- | --- |
| Oracle Cloud Always Free | No Brasil, o cadastro só aceita CNPJ |
| Banco gratuito do Render | Expira em 30 dias e é apagado depois de 14 dias de carência |
| Google Cloud e2-micro | 1 GB de RAM para Java + banco, só em regiões dos EUA, e IP fixo cobrado à parte |
| PC próprio + Cloudflare Tunnel | Endereço muda a cada início no modo gratuito, e o site só fica no ar com o PC ligado |
