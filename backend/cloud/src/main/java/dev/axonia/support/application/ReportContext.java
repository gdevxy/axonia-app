package dev.axonia.support.application;

import java.util.List;

import lombok.Builder;

/**
 * The facts that travel with a report. Everything except {@code page} and {@code browser} is resolved server-side and
 * is never read from the request body: a client that could set its own organization, permissions or attribution could
 * forge exactly the things triage relies on. The two client-supplied fields are accepted because lying about them only
 * makes the liar's own report harder to action.
 *
 * <p>
 * {@code permissions} rather than a role name, and not for style: the one call that resolves effective role names
 * requires {@code MEMBER_READ}, which an ordinary member does not hold, whereas
 * {@code AuthorizationGate#currentPermissions()} is ungated because {@code /access/me} already serves it to the caller
 * about themselves. It also answers the triage question better - knowing the reporter held {@code community:write} is
 * what separates a bug from a permission they never had.
 */
@Builder
public record ReportContext(String organizationId, String reporterSubject, String reporterName, String reporterEmail,
        List<String> permissions, String page, String browser, String buildId) {

    public ReportContext {
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
    }
}
