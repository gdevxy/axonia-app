package dev.axonia.broker.adapter.out.keycloak;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.testcontainers.Testcontainers;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * GitHub as Keycloak and a browser see it: the consent page, the token, the profile and the list of addresses. Whoever
 * {@link #signsInNext} named is the one who consents, and their login serves as code and as token.
 */
final class GitHubStub implements AutoCloseable {

    static final String HOST = "host.testcontainers.internal";

    private final HttpServer server;
    private final Map<String, String> profiles = new ConcurrentHashMap<>();
    private final Map<String, String> addresses = new ConcurrentHashMap<>();
    private volatile String next;

    GitHubStub() {

        try {
            server = HttpServer.create(new InetSocketAddress(0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/login/oauth/authorize", this::consent);
        server.createContext("/login/oauth/access_token",
                exchange -> answer(exchange, 200,
                        "{\"access_token\":\"%s\",\"token_type\":\"bearer\"}".formatted(
                                parameter(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8),
                                        "code"))));
        server.createContext("/user", exchange -> answer(exchange, 200, profiles.get(token(exchange))));
        server.createContext("/user/emails", this::listAddresses);
        server.start();
        Testcontainers.exposeHostPorts(server.getAddress().getPort());
    }

    /** Where a container finds it; a browser on this machine finds it on the same port of its own. */
    String url() {
        return "http://" + HOST + ":" + server.getAddress().getPort();
    }

    /** {@code name} and {@code publicAddress} may be null, as GitHub answers them for many people. */
    void person(int id, String login, String name, String publicAddress) {

        profiles.put(login, "{\"id\":%d,\"login\":\"%s\",\"name\":%s,\"email\":%s}".formatted(id, login, json(name),
                json(publicAddress)));
        signsInNext(login);
    }

    void signsInNext(String login) {
        next = login;
    }

    /** What GitHub lists for them, each written {@code address:primary:verified}; none makes the list unreadable. */
    void addressesOf(String login, String... listed) {

        if (listed.length == 0) {
            addresses.remove(login);
            return;
        }
        addresses.put(login,
                Arrays.stream(listed).map(entry -> entry.split(":"))
                        .map(part -> "{\"email\":\"%s\",\"primary\":%s,\"verified\":%s}".formatted((Object[]) part))
                        .toList().toString());
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void consent(HttpExchange exchange) throws IOException {

        var asked = exchange.getRequestURI().getRawQuery();
        exchange.getResponseHeaders().add("Location",
                parameter(asked, "redirect_uri") + "?code=" + next + "&state=" + rawParameter(asked, "state"));
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
    }

    private void listAddresses(HttpExchange exchange) throws IOException {

        var listed = addresses.get(token(exchange));
        answer(exchange, listed == null ? 404 : 200, listed == null ? "{\"message\":\"Not Found\"}" : listed);
    }

    private static void answer(HttpExchange exchange, int status, String body) throws IOException {

        var bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static String token(HttpExchange exchange) {
        return exchange.getRequestHeaders().getFirst("Authorization").substring("Bearer ".length());
    }

    private static String parameter(String query, String name) {
        return URLDecoder.decode(rawParameter(query, name), StandardCharsets.UTF_8);
    }

    private static String rawParameter(String query, String name) {

        return Arrays.stream(query.split("&")).filter(pair -> pair.startsWith(name + "=")).findFirst().orElseThrow()
                .substring(name.length() + 1);
    }

    private static String json(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }
}
