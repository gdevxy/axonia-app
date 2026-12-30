# Parity builds pin these to digests. Never make them Railway service variables: Railway passes a variable to any ARG of that name.
ARG JDK_IMAGE=eclipse-temurin:26-jdk
ARG JRE_IMAGE=eclipse-temurin:26-jre

# Build stage. Tests are NOT run here: the quality gate runs in CI (see .github/workflows/ci.yml)
# and a Docker build has no Docker daemon for Testcontainers.
FROM ${JDK_IMAGE} AS build
WORKDIR /build

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY core/pom.xml core/
COPY selfhosted-app/pom.xml selfhosted-app/
COPY cloud/pom.xml cloud/
RUN ./mvnw -B -pl cloud -am dependency:go-offline

COPY core/src/ core/src/
COPY selfhosted-app/src/ selfhosted-app/src/
COPY cloud/src/ cloud/src/
# -DskipTests, not -Dmaven.test.skip: cloud resolves core's test-jar, which the latter would not build.
RUN ./mvnw -B -pl cloud -am clean package -DskipTests

FROM ${JRE_IMAGE} AS runtime
WORKDIR /app

RUN groupadd --system axonia && useradd --system --gid axonia axonia
USER axonia

COPY --from=build --chown=axonia:axonia /build/cloud/target/axonia-cloud-1.0-SNAPSHOT.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
