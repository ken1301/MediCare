# syntax=docker/dockerfile:1.7
# ═══════════════════════════════════════════════════════════════
# MediCare Backend - Multi-stage Dockerfile
# ═══════════════════════════════════════════════════════════════
# Stage 1 (builder) : Maven + JDK 17  → build .jar
# Stage 2 (runtime) : Distroless Java 17 Debian 13 → run .jar
# Final image size  : ~200MB (vs ~600MB with full JDK)
# ═══════════════════════════════════════════════════════════════

# ──────────────────────────────────────────────────────────────
# STAGE 1: BUILDER
# ──────────────────────────────────────────────────────────────
FROM maven:3.9.6-eclipse-temurin-17 AS builder

WORKDIR /build

# Resolve dependencies in a reusable BuildKit cache before source changes
# invalidate the application compilation layer.
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2/repository \
    mvn dependency:go-offline -B --no-transfer-progress

COPY src ./src
COPY healthcheck ./healthcheck

# Build the application, skipping tests (tests run in CI/CD pipeline separately)
RUN --mount=type=cache,target=/root/.m2/repository \
    mvn clean package -DskipTests -B --no-transfer-progress
RUN javac --release 17 -d healthcheck/out healthcheck/Healthcheck.java

# Prepare writable runtime directories before entering the shell-free image.
RUN mkdir -p uploads/media

# ──────────────────────────────────────────────────────────────
# STAGE 2: RUNTIME (Production-ready, minimal image)
# ──────────────────────────────────────────────────────────────
FROM gcr.io/distroless/java17-debian13:nonroot@sha256:9a1ef1a994f57b543fb09b5a2d7ec5c8de638e310650d076998c9559eaeb6255 AS runtime

WORKDIR /app

# Copy only runtime artifacts with numeric non-root ownership.
COPY --from=builder --chown=65532:65532 /build/target/*.jar app.jar
COPY --from=builder --chown=65532:65532 /build/uploads uploads
COPY --from=builder --chown=65532:65532 /build/healthcheck/out/Healthcheck.class healthcheck/Healthcheck.class

USER 65532:65532

# Expose API port
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=5 CMD ["java", "-cp", "/app/healthcheck", "Healthcheck"]

# Health probing is performed externally because this image has no shell or HTTP client.

# JVM tuning for containers:
# -XX:+UseContainerSupport  → respect Docker memory limits
# -XX:MaxRAMPercentage=75.0 → use 75% of allocated container memory
ENTRYPOINT ["java", \
    "-XX:+UseContainerSupport", \
    "-XX:MaxRAMPercentage=75.0", \
    "-Djava.security.egd=file:/dev/./urandom", \
    "-jar", "app.jar"]
