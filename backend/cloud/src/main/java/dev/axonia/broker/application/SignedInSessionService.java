package dev.axonia.broker.application;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;

import dev.axonia.broker.application.port.out.IdentitySessions;
import dev.axonia.broker.application.port.out.SessionDevices;
import dev.axonia.broker.domain.DeviceLabel;
import dev.axonia.broker.domain.SignedInSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Everything a member's own session list is, beyond what the identity provider returns: which row is the caller, what
 * device each was reached from, and a total order over both.
 *
 * <p>
 * This composition used to live in the controller. It moved when the device join arrived, because the controller is an
 * HTTP adapter and this is three domain decisions in a row. The controller still reads the caller's claims, which is an
 * adapter's job, and passes them in.
 *
 * <p>
 * The offline-token measurement below was NOT re-taken on 26.7.3 by roadmap 0072's upgrade, and keeps the version it
 * was measured on for that reason: renaming a measurement nobody re-ran is a claim nobody checked.
 * {@code KeycloakSessionsAdapterTest} does drive a real 26.7.3, but it never requests a refresh grant, so it says
 * nothing about this. What the upgrade establishes is only that the full gate ran green on 26.7.3 in both suite orders.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SignedInSessionService {

    /**
     * Most recently active first, ties broken by id, for a total order - the identity provider's own ordering of these
     * rows is unspecified. {@code nullsLast} on both keys: {@link SignedInSession} permits a null id and a null
     * {@code lastSeenAt}, and {@link IdentitySessions} forbids neither, so a response missing a field on one row sorts
     * that row to the end rather than throwing and taking the whole page down with it.
     */
    private static final Comparator<SignedInSession> BY_MOST_RECENTLY_SEEN = Comparator
            .comparing(SignedInSession::lastSeenAt, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(SignedInSession::id, Comparator.nullsLast(Comparator.naturalOrder()));

    private final IdentitySessions identitySessions;
    private final SessionDevices sessionDevices;

    /**
     * The member's sessions, each named by its recorded device where one exists, with the row matching {@code sid}
     * marked current.
     *
     * <p>
     * The one row whose id matches the token's {@code sid} claim is marked current here, the only place that reads that
     * claim: {@link IdentitySessions} calls Keycloak as the service account, never with the caller's own token, so
     * every row it returns carries {@code current = false} until this method re-stamps one of them. Compared with
     * {@link Objects#equals} rather than {@code session.id().equals(...)}, matching {@code KeycloakSessionsAdapter}'s
     * own ownership check, because a {@code null} id is a permitted shape here too. A token that carries no {@code sid}
     * at all - a personal access token - simply marks nothing rather than failing.
     *
     * <p>
     * Verified live against Keycloak 26.6 (realm {@code axonia-dev}) on 2026-08-29: a password grant with
     * {@code scope=openid profile email} carries {@code sid}; adding the real bootstrap scope,
     * {@code organization:default}, still carries it alongside {@code org=default}. More tellingly, a refresh grant off
     * that token - the path {@code /auth/refresh} actually uses, and so the path every access token the SPA holds after
     * its first renewal comes from - carries the identical {@code sid} ({@code WzdiXrAOw3KI6z2883yUsFzJ} in both), and
     * that same value appears verbatim in {@code GET /admin/realms/axonia-dev/users/{id}/sessions}: the marking
     * survives renewal, which a password grant alone would not have shown. This holds because {@code sid} comes from
     * Keycloak's built-in {@code basic} client scope, and neither {@code axonia-realm.json} nor
     * {@code axonia-dev-realm.json} declares a {@code clientScopes} array of its own - a future realm import that added
     * one would replace every built-in scope, {@code basic} included, and would silently drop the {@code sid} mapper.
     * That is the failure mode to re-check if this marking ever goes quiet in production, not this method.
     */
    public List<SignedInSession> forMember(String userId, String sid) {

        var sessions = identitySessions.list(userId);
        var labels = sessionDevices.labels(sessions.stream().map(SignedInSession::id).toList());
        return sessions.stream()
                .map(session -> sid != null && Objects.equals(session.id(), sid) ? session.markCurrent() : session)
                .map(session -> named(session, labels)).sorted(BY_MOST_RECENTLY_SEEN).toList();
    }

    /**
     * The null-id guard is not defensive noise. {@link SignedInSession} permits a null id, the comparator above sorts
     * such a row last rather than failing the page, and the map this reads from is an immutable {@code Map.copyOf},
     * whose {@code get(null)} throws rather than answering null. Without the guard, the one degraded row every other
     * layer goes out of its way to tolerate would be the row that takes the whole page down.
     */
    private static SignedInSession named(SignedInSession session, Map<String, DeviceLabel> labels) {

        if (session.id() == null) {
            return session;
        }
        var label = labels.get(session.id());
        return label == null ? session : session.named(label);
    }

    /** Ends one of the member's own sessions, and forgets the device recorded for it. */
    public void end(String userId, String sessionId) {

        identitySessions.end(userId, sessionId);
        sessionDevices.forget(List.of(sessionId));
    }

    /**
     * Ends every session the member has open, and forgets every device recorded for them.
     *
     * <p>
     * The list has to be read first: the identity provider's sign-out-everywhere call answers with nothing, and the ids
     * it ended are the only way to know which labels to drop. A session opened between the list and the sign-out keeps
     * a label that is never refreshed again - nothing is left to send the request that would refresh it - but that
     * label's own TTL is what clears it, not a future request.
     */
    public void endAll(String userId) {

        var ended = endedIdsOrNone(userId);
        identitySessions.endAll(userId);
        sessionDevices.forget(ended);
    }

    /**
     * The read that finds which labels to forget must not be allowed to block the sign-out itself.
     * {@link SessionDevices} fails open by contract because nothing on this page is worth failing for, and the labels
     * it feeds this method are exactly that: a convenience, not the point. {@link IdentitySessions#list}, in contrast,
     * calls out to the identity provider and can fail for reasons unrelated to the sign-out that follows - a regression
     * on the role {@code KeycloakSessionsAdapter} needs for the read, distinct from the one it needs for the sign-out
     * itself, being the documented example. A member reaching for "sign out everywhere" after losing a device must
     * still get it, even if this read cannot answer; the labels left behind will still expire on their own.
     *
     * <p>
     * The catch is {@code RuntimeException}, wider than the transport failure this reasons about: it also swallows a
     * programming error in the mapping above, such as a {@code NullPointerException} from a shape
     * {@link IdentitySessions#list} was not expected to return. That is accepted, not overlooked - fail-open is still
     * the right call for a read that only feeds a best-effort cache cleanup, and a bug here would otherwise take the
     * sign-out down with it. Loud failure for that case is a job for monitoring the log line below, not for the
     * exception type caught.
     */
    private List<String> endedIdsOrNone(String userId) {

        try {
            return identitySessions.list(userId).stream().map(SignedInSession::id).toList();
        } catch (RuntimeException unavailable) {
            log.warn("Could not read a member's sessions before signing them all out; labels for those sessions "
                    + "will be forgotten only once their own expiry clears them", unavailable);
            return List.of();
        }
    }
}
