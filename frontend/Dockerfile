# Front-end compilado e servido pelo Caddy, que também faz o HTTPS automático
# (Let's Encrypt) e repassa a API e o WebSocket para o back-end.

FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM caddy:2-alpine
COPY --from=build /app/dist /srv
COPY Caddyfile /etc/caddy/Caddyfile
