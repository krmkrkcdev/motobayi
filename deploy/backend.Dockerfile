# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
# Maven deposu derlemeler arasında saklanır; testler CI'da koşar, burada yalnızca paketlenir.
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl app -am package -DskipTests \
 && cp app/target/motobayi-app-*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 pikero
COPY --from=build /app.jar /app/app.jar
USER pikero
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
