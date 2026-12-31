package dev.axonia.keycloak.assertion;

import java.util.function.Predicate;
import java.util.stream.StreamSupport;

import com.fasterxml.jackson.databind.JsonNode;

/** The address GitHub verified for somebody: the one they show in public, or else their primary one. */
final class GitHubAddresses {

    private GitHubAddresses() {
    }

    static String verified(JsonNode listed, String shown) {

        var preferred = first(listed, address -> address.path("email").asText().equalsIgnoreCase(shown));
        return preferred == null ? first(listed, address -> address.path("primary").asBoolean()) : preferred;
    }

    private static String first(JsonNode listed, Predicate<JsonNode> wanted) {

        return StreamSupport.stream(listed.spliterator(), false)
                .filter(address -> address.path("verified").asBoolean() && address.path("email").isTextual())
                .filter(wanted).map(address -> address.get("email").asText()).findFirst().orElse(null);
    }
}
