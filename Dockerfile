FROM eclipse-temurin:21-jdk-alpine AS builder

WORKDIR /app

# the wrapper brings the same gradle here as everywhere else
COPY gradlew build.gradle.kts gradle.properties settings.gradle.kts ./
COPY gradle ./gradle
COPY src/main ./src/main

# gradle and the dependencies live in a cache mount rather than in a warm-up layer, so they survive a change
# to the build files, which would throw the layer away
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon shadowJar

FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# 1000 is the usual first user on a linux host, so a mounted personality file is readable even when
# only its owner may read it
RUN adduser -u 1000 -D -s /bin/sh aibot
USER aibot

COPY --from=builder /app/build/libs/*-all.jar aibot.jar

HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
    CMD test $(( $(date +%s) - $(stat -c %Y /tmp/health 2>/dev/null || echo 0) )) -lt 90

ENTRYPOINT ["java", "-jar", "aibot.jar"]
