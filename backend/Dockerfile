# Imagem do back-end. Multi-arquitetura (amd64 e arm64, como a VM Ampere da Oracle).
# Os testes rodam no CI, contra um PostgreSQL de verdade; aqui só se empacota.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# Dependências primeiro: só são baixadas de novo quando o pom.xml muda.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package && cp target/grimorium-*.jar app.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 grimorium
COPY --from=build /app/app.jar app.jar
USER grimorium
EXPOSE 8080
# Limite de memória proporcional ao container, para caber com folga na VM gratuita.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
