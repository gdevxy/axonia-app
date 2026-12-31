package dev.axonia;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitAllStrategy;
import org.testcontainers.utility.MountableFile;

import tools.jackson.databind.json.JsonMapper;

/**
 * One Keycloak for the whole suite.
 *
 * <p>
 * Seven test classes need a real Keycloak, and each used to declare its own {@code @Container}. Booting this image with
 * {@code --import-realm} costs ~13s locally and more on a two-core CI runner, so seven boots were 41% of all backend
 * test time for 42 of the suite's tests. One container serves them all: the realms are imported once and the classes
 * run against it in turn.
 *
 * <p>
 * The image is the one production runs, read from {@code backend/keycloak/Dockerfile} by {@link KeycloakImage}. These
 * classes exist to catch Keycloak behaviour changes in login flows and the admin API, which is exactly what testing
 * against a different version hides.
 *
 * <p>
 * The configuration here is the union of what those seven asked for, never a compromise between them. Every realm any
 * of them imports is imported; {@code --features=organization} is on because three of them require it and it is inert
 * for the rest; the axonia theme is mounted because the smoke test reads it. A union is safe in a way a subset would
 * not be: no class gets less than it declared.
 *
 * <p>
 * The container is deliberately never stopped. Testcontainers' Ryuk reaps it when the JVM exits, which is the whole
 * point - a per-class lifecycle is exactly the cost being removed here.
 *
 * <p>
 * The trade this makes is isolation: realm state now carries across classes. That is the same hazard that broke tests
 * when JUnit parallelism was tried on this suite, so it is held in check the same way - by running the suite in both
 * orders. See {@code docs/dev} on suite order dependence before adding a class that mutates realm configuration.
 *
 * <p>
 * The Keycloak extension jar is copied in as a provider, and {@code start-dev} re-augments on boot so it is picked up
 * without an image build. {@code MountableFile} throws on a missing path, which is deliberate: a jar that was never
 * built must stop the suite rather than let it run against a Keycloak quietly missing the authenticator and report
 * green. It is built by the {@code build-keycloak-extension} execution in {@code backend/pom.xml}.
 *
 * <p>
 * Loading the jar is only half of it: an authenticator in no flow does nothing. {@link #configureFirstBrokerLogin()}
 * runs the same script production runs to install roadmap 0074's first-broker-login flow and bind it at realm level,
 * once, before any class here starts. That is a mutation of shared realm configuration, so it is deliberately done in
 * the one place every class already goes through rather than in any class's setup, where suite order would decide
 * whether it had happened yet. The realms' own fixture providers name {@code first broker login} explicitly, so the
 * rebinding leaves them on the built-in flow.
 */
public final class SharedKeycloak {

    /**
     * The realm's web client, and the secret a token request naming it must carry.
     *
     * <p>
     * It is a CONFIDENTIAL client since ADR-0036: the edge Worker performs the code exchange and authenticates with
     * this secret, which is what makes a refresh token lifted out of a session cookie useless on its own. Every test
     * that asks this realm for a token as {@code axonia-frontend} therefore has to authenticate too, and a request that
     * forgets comes back {@code 401 unauthorized_client} rather than with anything that hints at why.
     *
     * <p>
     * The value is the checked-in constant from {@code keycloak/axonia-dev-realm.json}, in the same spirit as the local
     * edge-gate secret: it protects nothing here, it keeps the request path the same shape as production's. It lives on
     * this class rather than in each test because five of them need it, and five copies of a credential is five places
     * to miss when it changes.
     */
    public static final String WEB_CLIENT = "axonia-frontend";

    public static final String WEB_CLIENT_SECRET = "local-dev-client-secret";

    private static final int HTTP_PORT = 8080;

    /**
     * Outer bound on the configure script. It makes about a dozen admin calls, each already bounded at 30s by the
     * script itself, and takes under two seconds against a healthy container: this is the ceiling for a Keycloak that
     * has stopped answering, not a budget the normal path spends.
     */
    private static final Duration SCRIPT_TIMEOUT = Duration.ofMinutes(5);

    private static final GenericContainer<?> CONTAINER = new GenericContainer<>(KeycloakImage.production())
            .withCommand("start-dev", "--import-realm", "--features=organization")
            .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin").withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin")
            .withEnv("GOOGLE_AXONIA_CLIENT_ID", "test").withEnv("GOOGLE_AXONIA_CLIENT_SECRET", "test")
            .withEnv("GITHUB_AXONIA_CLIENT_ID", "test").withEnv("GITHUB_AXONIA_CLIENT_SECRET", "test")
            .withEnv("KC_SPI_COOKIE__AXONIA_IDENTITY_COOKIE__REALMS", "axonia-dev")
            // The committed realm exports are mounted from the repository root, whichever module directory Surefire
            // starts in - no second copy on the test classpath.
            .withCopyFileToContainer(fromRepository("backend/keycloak/axonia-dev-realm.json"),
                    "/opt/keycloak/data/import/axonia-dev-realm.json")
            .withCopyFileToContainer(fromRepository("backend/keycloak/customer-acme-realm.json"),
                    "/opt/keycloak/data/import/customer-acme-realm.json")
            .withCopyFileToContainer(fromRepository("backend/keycloak/themes/axonia"), "/opt/keycloak/themes/axonia")
            .withCopyFileToContainer(fromRepository("backend/keycloak/extension/target/axonia-keycloak-linking.jar"),
                    "/opt/keycloak/providers/axonia-keycloak-linking.jar")
            .withExposedPorts(HTTP_PORT)
            // For a class that stands in for a provider on this machine, which it can only do after the start.
            .withAccessToHost(true)
            // Import order across the two files is not guaranteed, so waiting on one realm would let a class start
            // against a Keycloak that has not yet imported the realm it needs. Wait for both.
            .waitingFor(new WaitAllStrategy()
                    .withStrategy(
                            Wait.forHttp("/realms/axonia-dev/.well-known/openid-configuration").forPort(HTTP_PORT))
                    .withStrategy(
                            Wait.forHttp("/realms/customer-acme/.well-known/openid-configuration").forPort(HTTP_PORT))
                    .withStartupTimeout(Duration.ofMinutes(3)));

    static {
        CONTAINER.start();
        configureFirstBrokerLogin();
    }

    private SharedKeycloak() {
    }

    private static MountableFile fromRepository(String pathFromRoot) {

        return MountableFile.forHostPath(RepositoryRoot.file(pathFromRoot).toString());
    }

    /**
     * Installs roadmap 0074's first-broker-login flow by running the same script production runs.
     *
     * <p>
     * Here rather than in a test class's setup so it is deterministic for every class regardless of suite order, and by
     * running the real script rather than by a Java reimplementation so there is one description of the flow rather
     * than two that can drift. It is also the only thing in this build that exercises that script at all.
     *
     * <p>
     * A failure is fatal on purpose. Keycloak refuses to add an execution naming an authenticator provider it does not
     * know, so a missing or unloaded extension jar stops the suite here with the script's own message, instead of
     * letting every drive below run against a Keycloak that quietly lacks the fix and report green.
     *
     * <p>
     * Public, and not only called from the static block below, because {@code FirstBrokerLoginFlowTest} runs it a
     * second time to pin the idempotency production re-runs depend on. Two ProcessBuilder call sites for one script
     * would be two things to keep in step.
     *
     * <p>
     * Invoked through {@code bash} rather than executed directly: the script uses process substitution, and its
     * committed executable bit is one {@code core.fileMode} setting away from not surviving a checkout.
     *
     * <p>
     * Bounded, and killed on expiry. This runs from a static initializer, so an unbounded wait on a wedged Keycloak
     * would hang the whole build until the CI runner's own limit killed it, producing a red with no message at all
     * rather than one naming the server. The script bounds each of its own HTTP calls too; this is the outer bound for
     * everything those cannot see.
     *
     * <p>
     * The output goes to a file rather than being drained from the pipe, and that is what makes the bound real: reading
     * the pipe to end-of-stream blocks until the child closes it, which a wedged child does not do, so a
     * {@code readAllBytes} before the timed wait would hang exactly where the timeout is supposed to save us. Writing
     * to a file lets the child run unattended and leaves its output readable whether it finished or was killed.
     */
    public static void configureFirstBrokerLogin() {

        var script = RepositoryRoot.file("backend/keycloak/configure-first-broker-login.sh");
        try {
            var log = Files.createTempFile("configure-first-broker-login", ".log");
            try {
                runConfigureScript(script, log);
            } finally {
                Files.deleteIfExists(log);
            }
        } catch (IOException e) {
            throw new IllegalStateException("could not run " + script, e);
        }
    }

    private static void runConfigureScript(Path script, Path log) throws IOException {

        var process = new ProcessBuilder("bash", script.toString(), "axonia-dev").redirectErrorStream(true)
                .redirectOutput(log.toFile());
        process.environment().put("KC_BASE_URL", baseUrl());
        process.environment().put("KC_ADMIN_USER", "admin");
        process.environment().put("KC_ADMIN_PASS", "admin");

        var started = process.start();
        try {
            if (!started.waitFor(SCRIPT_TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                started.destroyForcibly();
                throw new IllegalStateException(("%s did not finish within %s against %s. Keycloak answered the "
                        + "container's wait strategy, so this is its admin API not responding.%n%s")
                        .formatted(script, SCRIPT_TIMEOUT, baseUrl(), Files.readString(log, StandardCharsets.UTF_8)));
            }
        } catch (InterruptedException e) {
            started.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while running " + script, e);
        }
        if (started.exitValue() != 0) {
            throw new IllegalStateException("%s exited %d against %s:%n%s".formatted(script, started.exitValue(),
                    baseUrl(), Files.readString(log, StandardCharsets.UTF_8)));
        }
    }

    /**
     * The running container, for the few things a URL cannot express - reading its logs when a broker login fails, for
     * instance. Callers must not stop or restart it: the whole suite shares this one instance.
     */
    public static GenericContainer<?> container() {
        return CONTAINER;
    }

    /** Host the container is reachable on, as Testcontainers resolved it. */
    public static String host() {
        return CONTAINER.getHost();
    }

    /** Ephemeral host port mapped to Keycloak's 8080. */
    public static int port() {
        return CONTAINER.getMappedPort(HTTP_PORT);
    }

    /** Base URL of the running Keycloak, e.g. {@code http://localhost:32768}. */
    public static String baseUrl() {
        return "http://%s:%d".formatted(host(), port());
    }

    /** Issuer URI for one realm, e.g. {@code http://localhost:32768/realms/axonia-dev}. */
    public static String issuer(String realm) {
        return "%s/realms/%s".formatted(baseUrl(), realm);
    }

    /**
     * A master-realm admin token for the container, for the few tests that must read what the running server actually
     * has in force rather than what a committed realm file declares. The bootstrap credentials are the ones this
     * container is started with above.
     */
    public static String adminToken() {

        var form = "grant_type=password&client_id=admin-cli&username=admin&password=admin";
        try (var http = HttpClient.newHttpClient()) {
            var response = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl() + "/realms/master/protocol/openid-connect/token"))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
                    HttpResponse.BodyHandlers.ofString());
            return JsonMapper.builder().build().readTree(response.body()).path("access_token").asString();
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException("could not obtain an admin token from " + baseUrl(), e);
        }
    }
}
