# The axonia authenticator that keeps a member one person across the aliases of their own SSO
# connection - see docs/adr/0038 and [[docs/roadmap/0074-the-rename-that-made-a-stranger]]. Built
# here rather than copied from the host so a deploy cannot ship an image whose provider jar somebody
# forgot to build; the whole image is then reproducible from this file and the repository alone.
# The build image floats on Maven 3 and moves its JDK only when Dependabot proposes it: the JDK here
# is the compiler, not the runtime, and the extension pom's <maven.compiler.release>21</maven.compiler.release>
# keeps the jar loadable by the Red Hat OpenJDK 21 that Keycloak runs on whatever JDK compiles it.
FROM maven:3-eclipse-temurin-27 AS extension
WORKDIR /extension
COPY extension/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY extension/src ./src
RUN mvn -q -B package -DskipTests

# The Keycloak version for the whole repository is this tag, and only this tag, named once: both
# stages below build on this stage, so they cannot drift apart. SharedKeycloak reads it from here.
# backend/compose.yaml and extension/pom.xml carry their own copy only because Dependabot must be able
# to bump them (the pom without an image rebuild suffix such as `-1`, which has no Maven artifact):
# .github/dependabot.yml moves all three in one pull request through its `keycloak` multi-ecosystem
# group, and KeycloakVersionPinTest fails the build if they drift and refuses a floating minor tag.
# A floating tag is what left this repository three patch releases behind in silence - Keycloak
# patches only its newest minor, so `26.6` simply stopped moving. The extension pom's drift is the
# worst: a provider jar compiled against a different minor than the server it loads into fails at
# class-load inside a running Keycloak. See docs/adr/0038-axonia-ships-a-keycloak-server-extension.md.
FROM quay.io/keycloak/keycloak:26.8.4-2 AS keycloak

FROM keycloak AS builder

ENV KC_DB=postgres
ENV KC_HEALTH_ENABLED=true
ENV KC_METRICS_ENABLED=true

# The theme must live in the image. A bind mount is a development convenience, and if this COPY is
# missing the production login page silently falls back to stock Keycloak.
COPY themes/axonia /opt/keycloak/themes/axonia

# Providers must be present before `kc.sh build`: the build is what augments Keycloak with them.
COPY --from=extension /extension/target/axonia-keycloak-linking.jar /opt/keycloak/providers/axonia-keycloak-linking.jar

RUN /opt/keycloak/bin/kc.sh build

FROM keycloak
COPY --from=builder /opt/keycloak/ /opt/keycloak/

# TLS terminates at the platform edge; Keycloak must trust the forwarded headers to build correct
# issuer and redirect URLs.
ENV KC_PROXY_HEADERS=xforwarded
ENV KC_HTTP_ENABLED=true

# The realms whose KEYCLOAK_IDENTITY cookie outlives a browser restart, as the app's own session does: without it a
# member still signed in to axonia after a restart meets a login form on entering another organization. See
# extension/src/main/java/dev/axonia/keycloak/session/PersistentIdentityCookieProvider.java.
ENV KC_SPI_COOKIE__AXONIA_IDENTITY_COOKIE__REALMS=axonia

# Bootstraps the production realm on first boot only. --import-realm skips a realm that already
# exists - it does NOT overwrite. This is load-bearing: the product creates identity-provider
# brokers in this realm at runtime through the Admin API, and an overwriting import would delete
# every customer's SSO connection on the next deploy. Never add a force/overwrite flag here.
COPY axonia-realm.json /opt/keycloak/data/import/axonia-realm.json

ENTRYPOINT ["/opt/keycloak/bin/kc.sh", "start", "--optimized", "--import-realm"]
