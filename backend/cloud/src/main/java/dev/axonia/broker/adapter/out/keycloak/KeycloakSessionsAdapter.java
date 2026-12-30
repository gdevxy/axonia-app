package dev.axonia.broker.adapter.out.keycloak;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.port.out.IdentitySessions;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.SessionNotOwnedException;
import dev.axonia.broker.domain.SignedInSession;

/**
 * Keycloak Admin-API adapter for a member's own signed-in sessions.
 *
 * <p>
 * Verified live against {@code quay.io/keycloak/keycloak:26.6} on 2026-08-29: a probe service account holding only the
 * realm-management roles {@code view-users} and {@code manage-users} got 200/204/204 on the three calls below - list,
 * delete-by-id, and logout-all. No wider role is granted for this, and none should be added.
 *
 * <p>
 * That boundary is now guarded, and used not to be. Roadmap 0072 dropped {@code manage-realm} from {@code axonia-svc}
 * in both realm files, so the service account the integration suite runs these calls as holds exactly the narrow set
 * this class needs and nothing wider. While it still held {@code manage-realm} nothing in the build could see this
 * boundary at all - every call passed under a grant that happened to cover everything - and the gap was recorded here
 * as known and accepted. A future Keycloak version that moved {@code DELETE /sessions/{id}} behind a broader role now
 * fails the gate instead.
 *
 * <p>
 * {@code DELETE /admin/realms/{realm}/sessions/{sessionId}} takes no user id, so {@link #end} lists {@code userId}'s
 * own sessions first and refuses when {@code sessionId} is not among them - see {@link SessionNotOwnedException}. This
 * is defence in depth behind the controller's own check, and the cheaper of the two places to test it.
 *
 * <p>
 * A session can also lapse in the window between that list and the delete itself, in which case Keycloak answers 404 to
 * a delete naming a session id that was valid a moment ago. {@link #end} maps that onto the same
 * {@link SessionNotOwnedException} rather than letting it propagate as a raw 500: from the caller's point of view a
 * session that just ended and one that was never theirs are the same answer, and the frontend already treats an
 * ended-session 404 as success for exactly this race - a second tab ending the same session must not strand the member
 * on an error that will never clear. A 403 or 5xx from the delete is deliberately left to propagate uncaught: either
 * means the service account's own permissions broke or Keycloak itself is unhealthy, neither of which the caller can
 * fix by being told "not your session", and folding either into a caller-facing 404 would hide a real operational
 * problem instead of surfacing it.
 *
 * <p>
 * Every session returned here carries {@code current = false}: this adapter calls Keycloak as the service account,
 * never as the caller, so it has nothing to compare a session id against. See {@link SignedInSession}.
 *
 * <p>
 * Measured live on 2026-08-29 against a realm holding 105 open sessions for one user: {@code GET /users/{id}/sessions}
 * returned all 105, and {@code ?first=0&max=2} also returned all 105 - {@code first} and {@code max} are ignored on
 * this route in 26.6. So {@link #list} cannot silently truncate, and {@link #end}'s ownership check cannot refuse a
 * session the caller genuinely owns just because it fell past a page boundary; no paging is needed here, and adding
 * {@code max} would do nothing.
 *
 * <p>
 * Measured live on 2026-08-29: an {@code offline_access} password grant against {@code axonia-frontend} is refused
 * outright ({@code not_allowed}, "Offline tokens not allowed for the user or client"), and neither
 * {@code axonia-realm.json} nor {@code axonia-dev-realm.json} grants that scope to anything. The gap this would open is
 * wider than just {@link #endAll}: {@link #list} reads {@code /users/{id}/sessions}, not
 * {@code /offline-sessions/{clientId}}, so a member could neither see nor end an offline session at all, on top of
 * {@link #endAll}'s {@code POST .../logout} not ending one either - but there are currently none to miss. This is realm
 * state, not code - a realm that later granted {@code offline_access} would reopen the gap, so re-check this
 * measurement before relying on it again rather than assuming it still holds.
 *
 * <p>
 * Roadmap 0072's upgrade to 26.7.3 drove the three session routes named above against the new image:
 * {@code KeycloakSessionsAdapterTest} runs them against a live Keycloak as the narrowed {@code axonia-svc}, and the
 * full gate ran green in both suite orders. The paging measurement above - that {@code first} and {@code max} are
 * ignored on this route - was not re-taken on 105 sessions, so it keeps the version it was measured on: renaming a
 * measurement nobody re-ran is a claim nobody checked.
 */
@Component
class KeycloakSessionsAdapter implements IdentitySessions {

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;

    KeycloakSessionsAdapter(@Qualifier("keycloakAdminRestClient") RestClient restClient,
            KeycloakGroupsProperties props) {
        this.restClient = restClient;
        this.props = props;
    }

    @Override
    public List<SignedInSession> list(String userId) {
        return fetchSessions(userId).stream().map(KeycloakSessionsAdapter::toSession).toList();
    }

    @Override
    public void end(String userId, String sessionId) {
        var owned = fetchSessions(userId).stream().anyMatch(session -> Objects.equals(sessionId, session.get("id")));
        if (!owned) {
            throw SessionNotOwnedException.of(sessionId);
        }
        try {
            restClient.delete().uri("/admin/realms/{realm}/sessions/{sessionId}", props.realm(), sessionId).retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound lapsedBetweenListAndDelete) {
            throw SessionNotOwnedException.of(sessionId);
        }
    }

    @Override
    public void endAll(String userId) {
        restClient.post().uri("/admin/realms/{realm}/users/{userId}/logout", props.realm(), userId).retrieve()
                .toBodilessEntity();
    }

    private List<Map<String, Object>> fetchSessions(String userId) {
        var sessions = restClient.get().uri("/admin/realms/{realm}/users/{userId}/sessions", props.realm(), userId)
                .retrieve().body(new ParameterizedTypeReference<List<Map<String, Object>>>() {
                });
        return sessions == null ? List.of() : sessions;
    }

    /**
     * The session representation carries {@code start} and {@code lastAccess} as epoch milliseconds, verified live
     * against {@code quay.io/keycloak/keycloak:26.6} - there is no user agent and no device name on it at all, which is
     * why {@link dev.axonia.broker.application.port.out.SessionDevices} exists and why every row this adapter builds
     * leaves {@code deviceLabel} null for {@code SignedInSessionService} to fill in.
     */
    private static SignedInSession toSession(Map<String, Object> raw) {
        return SignedInSession.builder().id((String) raw.get("id")).ipAddress((String) raw.get("ipAddress"))
                .startedAt(toInstant(raw.get("start"))).lastSeenAt(toInstant(raw.get("lastAccess"))).build();
    }

    /**
     * {@code null} for a missing or non-numeric timestamp rather than throwing. {@code SignedInSessionService}
     * documents that {@link SignedInSession} tolerates a {@code null} {@code lastSeenAt} precisely for a row like this
     * one, and its {@code nullsLast} comparator exists for the same reason - so the one layer that actually builds
     * these rows must not be the layer that turns a Keycloak build omitting one field into an NPE that 500s every
     * session in the list.
     */
    private static Instant toInstant(Object epochMillis) {
        return epochMillis instanceof Number number ? Instant.ofEpochMilli(number.longValue()) : null;
    }
}
