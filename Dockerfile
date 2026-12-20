# The support agent's image. Vercel's container runtime builds it from this root Dockerfile;
# it also runs anywhere else, such as Google Cloud Run.
#
#   docker build -t atm-support-agent .
#   docker run --rm -p 8080:8080 --env-file .env atm-support-agent

# LangBraid 0.1.1 is tagged but not yet on Maven Central, so it's built from its tag.
# Once it's published, build with --build-arg LANGBRAID_FROM_SOURCE=false (or delete this stage's RUN).
FROM maven:3.9-eclipse-temurin-21 AS langbraid
ARG LANGBRAID_FROM_SOURCE=true
ARG LANGBRAID_REF=0.1.1
RUN mkdir -p /root/.m2/repository && if [ "$LANGBRAID_FROM_SOURCE" = "true" ]; then \
      curl -fsSL "https://github.com/atmenterprise/langbraid/archive/refs/tags/${LANGBRAID_REF}.tar.gz" \
        | tar -xz -C /tmp \
      && cd "/tmp/langbraid-${LANGBRAID_REF}" \
      && mvn -B -ntp -q install -DskipTests \
           -pl langbraid-bom,langbraid-core,langbraid-gemini,langbraid-postgres,langbraid-otel,langbraid-otel-setup -am \
      && rm -rf "/tmp/langbraid-${LANGBRAID_REF}"; \
    fi

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY --from=langbraid /root/.m2/repository /root/.m2/repository
COPY pom.xml ./
RUN mvn -B -ntp -q dependency:go-offline -Dexcludes=uk.appsthatmatter.langbraid:langbraid-test || true
COPY src ./src
# Tests run in CI; here they would need Docker for the PostgreSQL test.
RUN mvn -B -ntp -q package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 --home-dir /app agent
WORKDIR /app
COPY --from=build /build/target/atm-support-agent-*-SNAPSHOT.jar app.jar
COPY knowledge ./knowledge
COPY skills ./skills
COPY prompts ./prompts
COPY config ./config
USER agent
# Vercel routes to port 80 unless the project sets PORT; set PORT=8080 there (a non-root user
# can't listen on 80).
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-Xshare:auto", "-jar", "app.jar"]
