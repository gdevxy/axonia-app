package dev.axonia.identity.application.scim;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import dev.axonia.identity.domain.UserAccount;

/**
 * What a patch makes of a profile. An add on a single-valued attribute replaces it (RFC 7644 3.5.2.1), and Entra sends
 * one for an attribute it has never sent before.
 */
record ScimUserPatch(List<Attribute> attributes) {

    private static final String CORE = "urn:ietf:params:scim:schemas:core:2.0:User:";
    private static final String ENTERPRISE = "urn:ietf:params:scim:schemas:extension:enterprise:2.0:User:";

    /** Named without the core schema, which a path may spell out (RFC 7644 3.10). */
    record Attribute(String name, Object value) {

        Attribute {
            if (name.regionMatches(true, 0, CORE, 0, CORE.length())) {
                name = name.substring(CORE.length());
            }
        }

        private String text() {

            return Objects.toString(value, null);
        }

        private boolean isActive() {

            return "active".equalsIgnoreCase(name);
        }
    }

    static ScimUserPatch of(ScimPatchRequest patch) {

        return new ScimUserPatch(patch.operations().stream().filter(
                operation -> "replace".equalsIgnoreCase(operation.op()) || "add".equalsIgnoreCase(operation.op()))
                .flatMap(ScimUserPatch::attributesOf).toList());
    }

    /** Without a path the value names the attributes itself (RFC 7644 3.5.2.3), as Okta sends {@code active}. */
    private static Stream<Attribute> attributesOf(ScimPatchOperation operation) {

        if (operation.path() != null) {
            return Stream.of(new Attribute(operation.path(), operation.value()));
        }
        return operation.value() instanceof Map<?, ?> attributes
                ? attributes.entrySet().stream()
                        .map(entry -> new Attribute(String.valueOf(entry.getKey()), entry.getValue()))
                : Stream.empty();
    }

    boolean statesActive() {

        return attributes.stream().anyMatch(attribute -> attribute.isActive() && attribute.value() != null);
    }

    UserAccount appliedTo(UserAccount account) {

        var builder = account.toBuilder();
        attributes.forEach(attribute -> replace(builder, attribute));
        return builder.build();
    }

    private static void replace(UserAccount.UserAccountBuilder builder, Attribute attribute) {

        if (attribute.isActive()) {
            var active = ActiveFlag.read(attribute.value());
            if (active != null) {
                builder.active(active);
            }
        } else if ("displayName".equalsIgnoreCase(attribute.name())) {
            builder.receivedName(attribute.text());
        } else if ("externalId".equalsIgnoreCase(attribute.name())) {
            builder.externalId(attribute.text());
        } else {
            replaceOrgUnit(builder, attribute);
        }
    }

    private static void replaceOrgUnit(UserAccount.UserAccountBuilder builder, Attribute attribute) {

        if ((ENTERPRISE + "organization").equalsIgnoreCase(attribute.name())) {
            builder.businessUnit(attribute.text());
        } else if ((ENTERPRISE + "division").equalsIgnoreCase(attribute.name())) {
            builder.department(attribute.text());
        } else if ((ENTERPRISE + "department").equalsIgnoreCase(attribute.name())) {
            builder.team(attribute.text());
        }
    }
}
