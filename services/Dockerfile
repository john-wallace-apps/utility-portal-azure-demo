# One image definition for all four services: docker build --build-arg MODULE=<module> services/
# The same image runs locally (compose) and in Azure (Container Apps); all config comes from env.
FROM eclipse-temurin:21-jdk AS build
ARG MODULE
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY contracts-java/pom.xml contracts-java/
# Shared libraries (NIS-16): JWT rules at runtime; test helpers at test scope only.
COPY service-security/pom.xml service-security/
COPY messaging/pom.xml messaging/
COPY test-support/pom.xml test-support/
COPY account-service/pom.xml account-service/
COPY mock-cis/pom.xml mock-cis/
COPY notification-worker/pom.xml notification-worker/
COPY payment-processor/pom.xml payment-processor/
# Test-only module (NIS-6): listed in the reactor, so its pom must be here or every build fails.
COPY db-schema-tests/pom.xml db-schema-tests/
RUN --mount=type=cache,target=/root/.m2 ./mvnw -q -B -pl "$MODULE" -am dependency:go-offline
COPY . .
RUN --mount=type=cache,target=/root/.m2 ./mvnw -q -B -pl "$MODULE" -am -DskipTests package \
    && cp "$MODULE/target/app.jar" /app.jar

FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 app
COPY --from=build /app.jar /app/app.jar
USER app
# Heap is capped by JAVA_OPTS from compose (-Xmx192m -XX:+UseSerialGC locally, NIS-2).
ENV JAVA_OPTS=""
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=6 \
  CMD curl -fsS http://localhost:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
