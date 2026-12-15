# The Myself Server's api: the app made by `./gradlew :server:installDist`.
# The build context is this folder:  docker build -t myself-server:latest apps/server
# Works with the classic builder of the NAS's Docker 24 (no COPY --link, no heredocs).

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY build/install/myself-server/ /app/
# Gradle's cache keeps jars as 600; the api runs as APP_UID, not root.
RUN chmod -R a+rX /app
ENV PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -q -O /dev/null http://127.0.0.1:8080/health || exit 1
ENTRYPOINT ["/app/bin/myself-server"]
