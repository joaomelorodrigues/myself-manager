# The Myself Manager Server's api, built from the repository with nothing but Docker: no JDK, no Android SDK.
# The build context is the repository's root (platform/docker-compose.yml builds it):
#   docker build -f apps/server/Dockerfile -t myself-manager-server .
# Dockerfile.dockerignore, beside this file, sends only what the build reads.

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew ./
COPY gradle/ gradle/
COPY apps/server/docker.settings.gradle.kts settings.gradle.kts
COPY libs/sharelink/src/commonMain/ libs/sharelink/src/commonMain/
COPY modules/workout/src/commonMain/composeResources/files/catalog/exercises.json modules/workout/src/commonMain/composeResources/files/catalog/
COPY apps/server/build.gradle.kts apps/server/
COPY apps/server/src/main/ apps/server/src/main/
# Gradle and the libraries stay in a cache between builds.
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon --quiet :server:installDist

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /src/apps/server/build/install/myself-manager-server/ /app/
# The api runs as APP_UID, not root.
RUN chmod -R a+rX /app
ENV PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -q -O /dev/null http://127.0.0.1:8080/health || exit 1
ENTRYPOINT ["/app/bin/myself-manager-server"]
