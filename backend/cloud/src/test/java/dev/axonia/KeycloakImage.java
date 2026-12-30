package dev.axonia;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The Keycloak image production runs, read from {@code backend/keycloak/Dockerfile}, the one place it is named for the
 * tests. Dependabot can bump the Dockerfile but not a Java literal, so a test that named the tag itself would keep a
 * Dependabot pull request red until a human copied the new tag across.
 */
final class KeycloakImage {

    static final String REPOSITORY = "quay.io/keycloak/keycloak";

    private static final Pattern FROM_TAG = Pattern.compile("^FROM quay\\.io/keycloak/keycloak:(\\S+)",
            Pattern.MULTILINE);

    private KeycloakImage() {
    }

    /** The tag of every {@code FROM quay.io/keycloak/keycloak} line in the Dockerfile, in order. */
    static List<String> dockerfileTags() {

        try {
            var dockerfile = Files.readString(RepositoryRoot.file("backend/keycloak/Dockerfile"));
            return FROM_TAG.matcher(dockerfile).results().map(match -> match.group(1)).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The full image reference production runs, e.g. {@code quay.io/keycloak/keycloak:26.8.2-1}. */
    static String production() {

        return REPOSITORY + ":" + dockerfileTags().getFirst();
    }
}
