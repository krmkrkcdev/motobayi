# syntax=docker/dockerfile:1
# Derleme aşaması derleyen makinenin işlemcisinde koşar; jar işlemciden bağımsızdır (Mac'te derleyip x86 sunucuya yollamak için).
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
# Maven deposu derlemeler arasında saklanır; testler CI'da koşar, burada yalnızca paketlenir.
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl app -am package -DskipTests \
 && cp app/target/motobayi-app-*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 pikero
COPY --from=build /app.jar /app/app.jar
USER pikero
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
