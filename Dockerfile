# Imagem única de produção: o front (React) é compilado e servido pelo próprio
# Spring Boot, então site, API e WebSocket ficam no mesmo endereço.
# Usada pelo Render (render.yaml). Os testes rodam no CI; aqui só se empacota.

FROM node:22-alpine AS front
WORKDIR /front
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS back
WORKDIR /back
# Dependências primeiro: só são baixadas de novo quando o pom.xml muda.
COPY backend/pom.xml .
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
COPY --from=front /front/dist ./src/main/resources/static
RUN mvn -B -q -DskipTests package && cp target/grimorium-*.jar app.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 grimorium
COPY --from=back /back/app.jar app.jar
USER grimorium
EXPOSE 8080
# Ajustes para caber em 512 MB e subir mais rápido numa CPU pequena (plano gratuito do Render).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-Xss512k", "-jar", "app.jar"]
