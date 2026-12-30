package dev.axonia.broker.domain;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * One user of the deployment's realm, as the Keycloak Admin API lists them: the fields a platform account is built
 * from, and what tells a person who can sign in apart from a client's service account or a disabled user.
 *
 * <p>
 * {@code createdAt} is {@code null} when Keycloak states no creation time, which the representation allows.
 * {@code awaitingPassword} is a user created with a password still to set, such as an enterprise's bootstrap
 * administrator: they have never signed in.
 */
public record RealmAccount(String subject, String username, String email, String displayName, Instant createdAt,
        boolean enabled, boolean awaitingPassword) {

    private static final String SERVICE_ACCOUNT_PREFIX = "service-account-";
    private static final String UPDATE_PASSWORD = "UPDATE_PASSWORD";

    /**
     * A person who can sign in and has: not a client's service-account user, which Keycloak names after the client
     * behind a fixed prefix, not a user an administrator has disabled, and not one still to set their first password.
     */
    public boolean canSignIn() {

        return enabled && !awaitingPassword && (username == null || !username.startsWith(SERVICE_ACCOUNT_PREFIX));
    }

    /**
     * Reads one entry of {@code GET /admin/realms/{realm}/users}. The display name joins the two name parts the way
     * {@code JwtClaimsReader} joins a token's, and falls back to the username when neither carries a value.
     */
    public static RealmAccount from(Map<String, Object> user) {

        var username = (String) user.get("username");
        var created = user.get("createdTimestamp") instanceof Number millis
                ? Instant.ofEpochMilli(millis.longValue())
                : null;
        return new RealmAccount((String) user.get("id"), username, (String) user.get("email"),
                displayName(user, username), created, !Boolean.FALSE.equals(user.get("enabled")),
                user.get("requiredActions") instanceof List<?> actions && actions.contains(UPDATE_PASSWORD));
    }

    private static String displayName(Map<String, Object> user, String username) {

        var joined = (part(user, "firstName") + " " + part(user, "lastName")).strip();
        return joined.isEmpty() ? username : joined;
    }

    private static String part(Map<String, Object> user, String field) {

        return user.get(field) instanceof String value ? value.strip() : "";
    }
}
