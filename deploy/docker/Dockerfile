# syntax=docker/dockerfile:1
# Stage 1: rebuild the C++ studio engine to WebAssembly (the built files are also committed).
FROM emscripten/emsdk:latest AS wasm
WORKDIR /src
COPY wasm/ wasm/
RUN mkdir -p src/main/resources/static/wasm && bash wasm/build.sh

# Stage 2: build the Spring Boot jar.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src/ src/
COPY --from=wasm /src/src/main/resources/static/wasm/ src/main/resources/static/wasm/
RUN mvn -B -q -DskipTests package

# Stage 3: small runtime image, non-root.
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 hub
WORKDIR /app
COPY --from=build /app/target/amienigma-hub-*.jar app.jar
USER hub
ENV SPRING_PROFILES_ACTIVE=prod JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
