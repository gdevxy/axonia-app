package dev.axonia.broker.adapter.out.keycloak;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import dev.axonia.SharedKeycloak;
import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.SessionNotOwnedException;
import dev.axonia.broker.domain.SignedInSession;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Real-Keycloak integration test for {@link KeycloakSessionsAdapter}, driven directly against {@link SharedKeycloak}
 * rather than a mock, because that is exactly where the permission-boundary and session-shape findings recorded on
 * {@link KeycloakSessionsAdapter}'s own Javadoc were verified, and a mock would only repeat what this test is meant to
 * prove.
 *
 * <p>
 * {@code dave} and {@code carol} are the two seeded users this class signs in as. Every other integration test that
 * signs a seeded user into a real session ({@code KeycloakSmokeTest}, {@code SessionLifetimeTest},
 * {@code HubKeycloakIntegrationTest}) uses {@code alice} and/or {@code bob}, and the backend suite runs in both
 * alphabetical and reverse-alphabetical order against the one shared container - so a test here that touched alice's or
 * bob's sessions could see sessions another class left behind, or leave its own for one of them to see. Neither seeded
 * user this class uses is touched anywhere else in the suite, and every test still starts and ends by clearing both
 * users' sessions rather than trusting that isolation.
 */
@Tag("integration")
class KeycloakSessionsAdapterTest {

    private static final String REALM = "axonia-dev";
    private static final String DAVE = "dave";
    private static final String CAROL = "carol";

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private static final KeycloakGroupsProperties PROPS = new KeycloakGroupsProperties(SharedKeycloak.baseUrl(), REALM,
            "axonia-svc", "s3cr3t");

    private final KeycloakSessionsAdapter sut = new KeycloakSessionsAdapter(
            KeycloakAdminClients.on(RestClient.builder().baseUrl(SharedKeycloak.baseUrl()), PROPS), PROPS);

    private String daveId;
    private String carolId;

    @BeforeEach
    void resolveUsersAndClearTheirSessions() throws Exception {

        daveId = userId(DAVE);
        carolId = userId(CAROL);
        sut.endAll(daveId);
        sut.endAll(carolId);
    }

    /**
     * Leaves the two users exactly as clean as it found them: without this, isolation from every other test in the
     * suite would hold only because nothing else happens to touch dave or carol, which is one-directional and
     * accidental rather than an invariant this class actually owns.
     */
    @AfterEach
    void clearSessionsAfterward() {

        sut.endAll(daveId);
        sut.endAll(carolId);
    }

    @Test
    void list_returnsEverySessionTheUserHasOpen() throws Exception {

        // given dave signed in twice, which opens two distinct sessions
        signIn(DAVE);
        signIn(DAVE);

        // when
        var sessions = sut.list(daveId);

        // then both are visible, neither is marked current (the adapter has no token to compare against), the ids are
        // genuinely distinct, and the timestamps/ipAddress are the real thing rather than a null or a mis-scaled
        // epoch value (a start stamped in epoch seconds and read as epoch millis would read as the year 1970, and one
        // read as epoch millis but written from an already-epoch-seconds source would read as the year 57000 - either
        // way, nowhere near "now")
        assertThat(sessions).hasSize(2);
        assertThat(sessions).extracting(SignedInSession::current).containsOnly(false);
        assertThat(sessions).extracting(SignedInSession::id).doesNotHaveDuplicates();
        assertThat(sessions).allSatisfy(session -> {
            assertThat(session.startedAt()).isCloseTo(Instant.now(), within(2, ChronoUnit.MINUTES));
            assertThat(session.lastSeenAt()).isCloseTo(Instant.now(), within(2, ChronoUnit.MINUTES));
            assertThat(session.ipAddress()).isNotBlank();
        });
    }

    @Test
    void end_removesExactlyTheGivenSessionAndLeavesTheOtherOpen() throws Exception {

        // given two sessions for dave
        signIn(DAVE);
        signIn(DAVE);
        var before = sut.list(daveId);
        assertThat(before).hasSize(2);
        var toEnd = before.getFirst().id();
        var toKeep = before.getLast().id();

        // when
        sut.end(daveId, toEnd);

        // then only the other one remains
        var after = sut.list(daveId);
        assertThat(after).extracting(SignedInSession::id).containsExactly(toKeep);
    }

    @Test
    void end_refusesASessionThatBelongsToADifferentUser() throws Exception {

        // given a session of dave's and a session of carol's
        signIn(DAVE);
        signIn(CAROL);
        var daveSessionId = sut.list(daveId).getFirst().id();
        var carolSessionId = sut.list(carolId).getFirst().id();

        // when dave's session id is asked for under carol's user id
        assertThatThrownBy(() -> sut.end(carolId, daveSessionId)).isInstanceOf(SessionNotOwnedException.class);

        // then neither session was touched
        assertThat(sut.list(daveId)).extracting(SignedInSession::id).containsExactly(daveSessionId);
        assertThat(sut.list(carolId)).extracting(SignedInSession::id).containsExactly(carolSessionId);
    }

    @Test
    void endAll_removesEverySessionForTheUser() throws Exception {

        // given two sessions for dave and one, untouched, for carol
        signIn(DAVE);
        signIn(DAVE);
        signIn(CAROL);
        var carolSessionId = sut.list(carolId).getFirst().id();

        // when
        sut.endAll(daveId);

        // then dave has nothing left and carol's own session was not touched
        assertThat(sut.list(daveId)).isEmpty();
        assertThat(sut.list(carolId)).extracting(SignedInSession::id).containsExactly(carolSessionId);
    }

    /** Password grant on the confidential web client, purely for the session it opens as a side effect. */
    private void signIn(String username) throws Exception {

        var form = "grant_type=password&client_id=" + SharedKeycloak.WEB_CLIENT + "&client_secret="
                + SharedKeycloak.WEB_CLIENT_SECRET + "&username=" + username + "&password=password&scope=openid";
        var response = http.send(
                HttpRequest.newBuilder(URI.create(SharedKeycloak.issuer(REALM) + "/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("password grant for %s: %s", username, response.body()).isEqualTo(200);
    }

    /** Resolves a seeded realm user's id via the Admin API, authenticating as the master-realm bootstrap admin. */
    private String userId(String username) throws Exception {

        var response = http.send(
                HttpRequest
                        .newBuilder(URI.create(SharedKeycloak.baseUrl() + "/admin/realms/" + REALM
                                + "/users?exact=true&username=" + username))
                        .header("Authorization", "Bearer " + adminToken()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET users?username=%s: %s", username, response.body()).isEqualTo(200);
        return jsonMapper.readTree(response.body()).get(0).get("id").asString();
    }

    private String adminToken() throws Exception {

        var form = "grant_type=password&client_id=admin-cli&username=admin&password=admin";
        var response = http.send(HttpRequest
                .newBuilder(URI.create(SharedKeycloak.baseUrl() + "/realms/master/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("admin token: %s", response.body()).isEqualTo(200);
        return jsonMapper.readTree(response.body()).get("access_token").asString();
    }
}
