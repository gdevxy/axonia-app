package dev.axonia.broker.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.application.port.out.IdentitySessions;
import dev.axonia.broker.application.port.out.SessionDevices;
import dev.axonia.broker.domain.DeviceLabel;
import dev.axonia.broker.domain.SignedInSession;

import static org.assertj.core.api.Assertions.assertThat;

class SignedInSessionServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-31T10:00:00Z");

    private final Map<String, DeviceLabel> held = new HashMap<>();
    private final List<String> forgotten = new ArrayList<>();
    private final List<SignedInSession> open = new ArrayList<>();

    private boolean listFails;

    /**
     * {@code labels} answers {@code Map.copyOf(found)}, not the mutable {@code found} itself, deliberately matching
     * {@code RedisSessionDevices#paired}'s own {@code Map.copyOf(...)} - whose {@code get(null)} throws rather than
     * answering null. A fake that answered a plain {@code HashMap} here would let {@code SignedInSessionService}'s
     * null-id guard be deleted without failing a single test in this class, which is worse than not testing the guard
     * at all.
     */
    private final SessionDevices devices = new SessionDevices() {
        @Override
        public void record(String sessionId, DeviceLabel label) {
            held.put(sessionId, label);
        }

        @Override
        public Map<String, DeviceLabel> labels(Collection<String> sessionIds) {
            var found = new HashMap<String, DeviceLabel>();
            sessionIds.stream().filter(held::containsKey).forEach(id -> found.put(id, held.get(id)));
            return Map.copyOf(found);
        }

        @Override
        public void forget(Collection<String> sessionIds) {
            forgotten.addAll(sessionIds);
            sessionIds.forEach(held::remove);
        }
    };

    private final IdentitySessions sessions = new IdentitySessions() {
        @Override
        public List<SignedInSession> list(String userId) {
            if (listFails) {
                throw new IllegalStateException("Keycloak unavailable");
            }
            return List.copyOf(open);
        }

        @Override
        public void end(String userId, String sessionId) {
            open.removeIf(session -> sessionId.equals(session.id()));
        }

        @Override
        public void endAll(String userId) {
            open.clear();
        }
    };

    private final SignedInSessionService service = new SignedInSessionService(sessions, devices);

    private static SignedInSession session(String id, Instant lastSeen) {
        return SignedInSession.builder().id(id).ipAddress("203.0.113.7").startedAt(NOW.minusSeconds(3600))
                .lastSeenAt(lastSeen).build();
    }

    @Test
    void namesEachSessionByTheDeviceRecordedForIt() {

        open.add(session("session-a", NOW));
        held.put("session-a", new DeviceLabel("Chrome on macOS"));

        assertThat(service.forMember("user-a", "session-a")).singleElement()
                .satisfies(row -> assertThat(row.deviceLabel()).isEqualTo("Chrome on macOS"));
    }

    @Test
    void leavesASessionUnnamedRatherThanGuessingWhenNothingWasRecorded() {

        open.add(session("session-a", NOW));

        assertThat(service.forMember("user-a", "session-a")).singleElement()
                .satisfies(row -> assertThat(row.deviceLabel()).isNull());
    }

    @Test
    void marksTheSessionTheRequestIsAskingThrough() {

        open.add(session("session-a", NOW));
        open.add(session("session-b", NOW.minusSeconds(60)));

        assertThat(service.forMember("user-a", "session-b")).extracting(SignedInSession::id, SignedInSession::current)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("session-a", false),
                        org.assertj.core.groups.Tuple.tuple("session-b", true));
    }

    @Test
    void sortsMostRecentlySeenFirstAndSortsAMissingTimestampLast() {

        open.add(session("session-old", NOW.minusSeconds(600)));
        open.add(session("session-none", null));
        open.add(session("session-new", NOW));

        assertThat(service.forMember("user-a", null)).extracting(SignedInSession::id).containsExactly("session-new",
                "session-old", "session-none");
    }

    @Test
    void breaksATieOnLastSeenAtByIdWithANullIdSortingLast() {

        // given - both rows share one lastSeenAt, so the primary comparator key alone cannot order them; one of the
        // two also carries a null id, exercising nullsLast on the tie-break key itself
        open.add(session(null, NOW));
        open.add(session("session-a", NOW));

        assertThat(service.forMember("user-a", null)).extracting(SignedInSession::id).containsExactly("session-a",
                null);
    }

    @Test
    void toleratesANullIdSessionRatherThanLookingUpALabelForIt() {

        open.add(session(null, NOW));

        assertThat(service.forMember("user-a", null)).singleElement().satisfies(row -> {
            assertThat(row.deviceLabel()).isNull();
            assertThat(row.current()).isFalse();
        });
    }

    @Test
    void marksNothingWhenTheTokenCarriesNoSidEvenAgainstARowWithANullId() {

        // given - a personal access token carries sid = null; Objects.equals(null,
        // null) is true, so a naive comparison would wrongly stamp a degraded null-id row as the caller's own
        open.add(session(null, NOW));
        open.add(session("session-a", NOW.minusSeconds(60)));

        assertThat(service.forMember("user-a", null)).extracting(SignedInSession::current).containsOnly(false);
    }

    @Test
    void forgetsTheLabelOfASessionItEnds() {

        open.add(session("session-a", NOW));
        held.put("session-a", new DeviceLabel("Chrome on macOS"));

        service.end("user-a", "session-a");

        assertThat(forgotten).containsExactly("session-a");
    }

    @Test
    void forgetsEveryLabelWhenEveryonesSessionsEnd() {

        open.add(session("session-a", NOW));
        open.add(session("session-b", NOW));

        service.endAll("user-a");

        assertThat(forgotten).containsExactlyInAnyOrder("session-a", "session-b");
        assertThat(open).isEmpty();
    }

    @Test
    void endsEverySessionEvenWhenReadingTheListToForgetLabelsFails() {

        // given - the read that finds which labels to forget is a convenience; the sign-out itself is the point and
        // must go through regardless of whether the identity provider answers this particular read
        open.add(session("session-a", NOW));
        held.put("session-a", new DeviceLabel("Chrome on macOS"));
        listFails = true;

        service.endAll("user-a");

        assertThat(open).isEmpty();
        assertThat(forgotten).isEmpty();
    }
}
