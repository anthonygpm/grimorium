# Deploy na Oracle Cloud (Always Free)

O Grimorium roda numa VM gratuita da Oracle com Docker: PostgreSQL, back-end, front servido pelo Caddy (HTTPS automático) e backup diário do banco. Depois de configurado, **todo merge na `main` com CI verde faz o deploy sozinho**.

| Peça | O que faz |
| --- | --- |
| `deploy/compose.prod.yaml` | Sobe banco, back-end, web (Caddy) e backup |
| `frontend/Caddyfile` | HTTPS, front, e repasse de `/api`, `/ws` e login do Discord para o back-end |
| `.github/workflows/deploy.yml` | Depois do CI da `main`, entra na VM por SSH e atualiza |
| `deploy/.env` (só na VM) | Domínio, senha do banco e chaves do Discord |

Tempo estimado: 1 hora na primeira vez.

## 1. Conta e VM na Oracle

1. Crie a conta em [oracle.com/cloud/free](https://www.oracle.com/cloud/free/). O cartão é pedido só para verificação; recursos *Always Free* não são cobrados.
   - **Região inicial (home region):** escolha **Brazil East (São Paulo)** ou **Brazil Southeast (Vinhedo)**. Ela não pode ser trocada depois, e os recursos gratuitos ficam nela.
2. Crie a VM em *Compute → Instances → Create instance*:
   - **Imagem:** Ubuntu 24.04
   - **Shape:** `VM.Standard.A1.Flex` (Ampere, ARM) com **1 OCPU e 6 GB**. Sobra para o grupo e deixa cota livre.
   - **SSH keys:** baixe a chave privada que a Oracle gerar (é a *sua* chave de acesso).
   - Se aparecer **"Out of capacity"**, tente outro *availability domain* ou mais tarde. Como último recurso, `VM.Standard.E2.1.Micro` (AMD, 1 GB) funciona, mas precisa de swap (passo 3).
3. Anote o **IP público** da VM. Para ele não mudar, em *Networking → Reserved public IPs* reserve um IP e associe à VM.

## 2. Liberar as portas 80 e 443

A Oracle bloqueia em **dois lugares**; os dois precisam ser abertos.

1. **Na nuvem:** *Networking → Virtual cloud networks → (sua VCN) → Security lists → Default* → *Add ingress rules*:
   - Origem `0.0.0.0/0`, TCP, porta **80**
   - Origem `0.0.0.0/0`, TCP, porta **443**
2. **Dentro da VM** (as imagens Ubuntu da Oracle vêm com `iptables` fechando tudo):
   ```bash
   ssh -i chave-da-oracle.key ubuntu@IP_DA_VM
   sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
   sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
   sudo netfilter-persistent save
   ```

## 3. Docker e o código na VM

```bash
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker ubuntu
exit   # saia e entre de novo para o grupo docker valer
```

```bash
git clone https://github.com/anthonygpm/grimorium.git ~/grimorium
```

Só na VM de 1 GB (AMD), crie swap de 2 GB:
```bash
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

## 4. Domínio grátis (DuckDNS)

O HTTPS precisa de um nome; o IP sozinho não serve.

1. Entre em [duckdns.org](https://www.duckdns.org) com sua conta do GitHub ou Google.
2. Crie um subdomínio (ex.: `grimorium` → `grimorium.duckdns.org`) e coloque o **IP público** da VM.

Com o IP reservado (passo 1.3), não é preciso atualizar o DuckDNS depois.

## 5. Configuração e primeira subida

```bash
cd ~/grimorium
cp deploy/.env.example deploy/.env
nano deploy/.env
```

Preencha `DOMINIO` (ex.: `grimorium.duckdns.org`), `EMAIL_ACME` (seu e-mail) e `DB_PASSWORD` (gere com `openssl rand -base64 32`). Deixe `PERFIS=producao` por enquanto (só e-mail e senha).

```bash
docker compose -f deploy/compose.prod.yaml --env-file deploy/.env up -d --build
docker compose -f deploy/compose.prod.yaml --env-file deploy/.env logs -f
```

A primeira compilação leva alguns minutos. Quando aparecer `Started GrimoriumApplication` e o Caddy obtiver o certificado, abra `https://grimorium.duckdns.org`.

## 6. Deploy automático pelo GitHub

1. **No seu computador**, gere uma chave só para o deploy (sem senha):
   ```bash
   ssh-keygen -t ed25519 -f grimorium_deploy -N "" -C "deploy do grimorium"
   ```
2. **Na VM**, autorize a chave pública:
   ```bash
   echo "CONTEÚDO DE grimorium_deploy.pub" >> ~/.ssh/authorized_keys
   ```
3. **No GitHub**, em *Settings → Secrets and variables → Actions → New repository secret*:

   | Nome | Valor |
   | --- | --- |
   | `VM_HOST` | IP público da VM |
   | `VM_USUARIO` | `ubuntu` |
   | `VM_CHAVE_SSH` | conteúdo inteiro do arquivo `grimorium_deploy` (a chave **privada**) |

4. Teste em *Actions → Deploy → Run workflow*. A partir daí, cada merge na `main` com CI verde atualiza o site.

Apague `grimorium_deploy` do seu computador depois de cadastrar o segredo, ou guarde-o num gerenciador de senhas.

## 7. Login com Discord (quando quiser ligar)

1. Em [discord.com/developers/applications](https://discord.com/developers/applications), crie um app. Em *OAuth2*, adicione o redirect:
   `https://grimorium.duckdns.org/login/oauth2/code/discord`
2. No `deploy/.env` da VM:
   ```
   PERFIS=producao,discord
   DISCORD_CLIENT_ID=...
   DISCORD_CLIENT_SECRET=...
   ```
3. `docker compose -f deploy/compose.prod.yaml --env-file deploy/.env up -d`

## Backups

O serviço `backup` faz um `pg_dump` compactado **por dia** em `~/grimorium/deploy/backups/` e apaga os com mais de 7 dias.

Restaurar um backup (substitui os dados atuais):
```bash
cd ~/grimorium
docker compose -f deploy/compose.prod.yaml --env-file deploy/.env stop backend
docker compose -f deploy/compose.prod.yaml --env-file deploy/.env exec -T postgres \
  psql -U grimorium -d postgres -c "DROP DATABASE grimorium WITH (FORCE);" -c "CREATE DATABASE grimorium OWNER grimorium;"
gunzip -c deploy/backups/grimorium-AAAA-MM-DD_HHMM.sql.gz | \
  docker compose -f deploy/compose.prod.yaml --env-file deploy/.env exec -T postgres psql -U grimorium -d grimorium
docker compose -f deploy/compose.prod.yaml --env-file deploy/.env start backend
```

Os backups ficam na mesma VM: protegem contra erro de migração ou exclusão acidental, não contra perder a VM. Para isso, copie de vez em quando para fora (ex.: `scp`).

## Problemas comuns

| Sintoma | Causa provável |
| --- | --- |
| Site não abre, nem em HTTP | Portas fechadas: confira os **dois** lugares do passo 2 |
| Caddy não obtém certificado | DuckDNS apontando para IP errado, ou porta 80 fechada |
| Login funciona mas a mesa não atualiza ao vivo | Algo entre o navegador e a VM bloqueando WebSocket; confira os logs do `web` |
| Deploy do GitHub falha no SSH | `VM_CHAVE_SSH` sem a primeira/última linha, ou chave pública não está no `authorized_keys` |
