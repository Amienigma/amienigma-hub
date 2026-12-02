# Vercel Container Runtime image (Vercel Functions running an OCI image). vercel.json points the `app` service at this file;
# the build context is the repository root.
# The C++ studio engine is prebuilt and committed (src/main/resources/static/wasm), so no Emscripten stage here;
# deploy/docker/Dockerfile still rebuilds it from wasm/step808.cpp for self-hosting.

# Stage 1: build the Spring Boot jar and explode it into the CDS-friendly layout.
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src/ src/
RUN mvn -B -q -DskipTests package \
 && java -Djarmode=tools -jar target/amienigma-hub-0.1.0.jar extract --destination /app/out

# Stage 2: runtime. Instances scale to zero when idle, so startup time matters:
#  - JDK 25 AOT cache (JEP 483/514/515: classes loaded+linked and method profiles) recorded by a training run
#    (context refresh only, against a throwaway in-memory H2 DB). The jar itself targets Java 21.
#  - SerialGC + C1-only JIT: the function gets 1 vCPU, and short-lived instances rarely reach C2 anyway
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 hub
WORKDIR /app
COPY --from=build /app/out/ ./
RUN SPRING_PROFILES_ACTIVE=prod \
    HUB_DB_URL="jdbc:h2:mem:cds;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" \
    HUB_DB_USER=sa HUB_DB_PASSWORD= HUB_DEMO_SEED=false \
    java -XX:AOTCacheOutput=/app/app.aot -XX:+UseSerialGC -XX:TieredStopAtLevel=1 \
         -Dspring.context.exit=onRefresh -jar amienigma-hub-0.1.0.jar \
 && ls -la /app/app.aot
USER hub
# Vercel routes traffic to $PORT (set PORT=8080 in the project's environment variables; the default would be 80).
ENV SPRING_PROFILES_ACTIVE=prod PORT=8080 \
    JAVA_OPTS="-XX:AOTCache=/app/app.aot -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:MaxRAMPercentage=70 -Xss512k -Dspring.jmx.enabled=false"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/amienigma-hub-0.1.0.jar"]
