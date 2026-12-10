FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S pulsemeet && adduser -S pulsemeet -G pulsemeet
COPY --from=build /app/target/*.jar app.jar
RUN mkdir -p /app/uploads && chown -R pulsemeet:pulsemeet /app
USER pulsemeet
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
