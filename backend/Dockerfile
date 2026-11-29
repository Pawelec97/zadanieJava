# Etap 1: build (JDK 21 + Maven) — lokalnie nie jest potrzebna Java 21
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# Etap 2: uruchomienie (sam JRE)
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/catalog-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
