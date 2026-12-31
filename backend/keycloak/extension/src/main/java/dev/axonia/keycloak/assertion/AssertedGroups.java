package dev.axonia.keycloak.assertion;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.UserModel;

/**
 * The groups a connection asserts, stored as {@code alias:group}. The first separator ends the alias, which never
 * contains one, so a group may.
 */
final class AssertedGroups {

    static final String ATTRIBUTE = "groups";
    private static final char SEPARATOR = ':';

    private AssertedGroups() {
    }

    static void tag(BrokeredIdentityContext context) {

        var alias = context.getIdpConfig().getAlias();
        // Keycloak carries the value through its flow by class name, and casts back to it.
        var tagged = new ArrayList<String>();
        assertedBy(context).forEach(group -> tagged.add(alias + SEPARATOR + group));
        context.setUserAttribute(ATTRIBUTE, tagged);
    }

    /**
     * Replaces the groups of the arriving connection, whichever of its aliases stored them. Those of another connection
     * stay for as long as its provider exists.
     */
    static void store(KeycloakSession session, UserModel user, BrokeredIdentityContext context) {

        var held = user.getAttributeStream(ATTRIBUTE).toList();
        var next = Stream.concat(held.stream().filter(entry -> isOfAnother(session, context, entry)),
                assertedBy(context).stream()).toList();
        if (!next.equals(held)) {
            user.setAttribute(ATTRIBUTE, next);
        }
    }

    private static boolean isOfAnother(KeycloakSession session, BrokeredIdentityContext context, String entry) {

        var end = entry.indexOf(SEPARATOR);
        if (end < 1) {
            return false;
        }
        var alias = entry.substring(0, end);
        return session.identityProviders().getByAlias(alias) != null
                && !Connections.share(session, context.getIdpConfig(), alias);
    }

    private static List<String> assertedBy(BrokeredIdentityContext context) {
        return context.getAttributes().getOrDefault(ATTRIBUTE, List.of());
    }
}
