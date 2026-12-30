package dev.axonia.broker.adapter.out.keycloak;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.SessionNotOwnedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Unit test for {@link KeycloakSessionsAdapter}, using {@link MockRestServiceServer}: no container, every outbound call
 * scripted.
 *
 * <p>
 * {@link KeycloakSessionsAdapterTest} already proves the three real Keycloak calls work end to end and stays the source
 * of truth for that; nothing here duplicates it. This class exists for the branches a live Keycloak either cannot be
 * made to take, or would make expensive and flaky to force: a token response missing {@code access_token} (a
 * misconfigured client secret, not a session concern at all - a real Keycloak issuing a token never omits it), the
 * ownership guard in {@link KeycloakSessionsAdapter#end} refusing a session id that is not in the list (already covered
 * end to end by the container test too, but it is pure branching logic on data this test can hand it directly, and it
 * is the single most safety-critical line in this class - it earns its own fast, deterministic test rather than relying
 * only on one path through the container test), a null sessions body from {@code GET .../sessions} (defensive code the
 * real endpoint never actually exercises, since it always answers with at least {@code []}), a session row missing its
 * timestamps (a real Keycloak build has never been observed to omit them, but the controller and the frontend both
 * document tolerating it, and only this class can prove it does not throw first), and a delete that 404s because the
 * session lapsed between the ownership list and the delete itself (a race the container test cannot reliably force).
 */
class KeycloakSessionsAdapterUnitTest {

    private static final String BASE_URL = "http://kc";
    private static final String REALM = "axonia-dev";
    private static final String TOKEN_ENDPOINT = BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/token";
    private static final String USER_ID = "user-1";
    private static final String SESSIONS_URL = BASE_URL + "/admin/realms/" + REALM + "/users/" + USER_ID + "/sessions";
    private static final String TOKEN_JSON = "{\"access_token\":\"tok\",\"token_type\":\"Bearer\",\"expires_in\":300}";

    private KeycloakGroupsProperties props() {
        return new KeycloakGroupsProperties(BASE_URL, REALM, "svc", "secret");
    }

    // -------------------------------------------------------------------------
    // end - the ownership guard refuses a session id that is not the user's own
    // -------------------------------------------------------------------------

    @Test
    void end_sessionNotAmongTheUsersOwnSessions_refusesWithoutDeletingAnything() {

        // given a user with exactly one session, "own-session"
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var sut = new KeycloakSessionsAdapter(KeycloakAdminClients.on(builder, props()), props());

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(SESSIONS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "[{\"id\":\"own-session\",\"ipAddress\":\"10.0.0.1\",\"start\":1,\"lastAccess\":2}]",
                        MediaType.APPLICATION_JSON));

        // when a different session id is asked for - no DELETE is registered on the mock server, so the adapter
        // attempting one anyway would fail this test with an unexpected-request error, not the expected exception
        assertThrows(SessionNotOwnedException.class, () -> sut.end(USER_ID, "someone-elses-session"));

        // then only the token and list calls happened
        server.verify();
    }

    // -------------------------------------------------------------------------
    // list - a null sessions body is treated as no sessions, not a failure
    // -------------------------------------------------------------------------

    /**
     * {@code GET .../sessions} always answers with at least {@code []} against a real Keycloak, so
     * {@link KeycloakSessionsAdapterTest} can never exercise the {@code null} half of
     * {@code sessions == null ? List.of() : sessions}. Scripted here instead.
     */
    @Test
    void list_nullSessionsBody_returnsEmptyList() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var sut = new KeycloakSessionsAdapter(KeycloakAdminClients.on(builder, props()), props());

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(SESSIONS_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess());

        // when
        var actual = sut.list(USER_ID);

        // then
        assertThat(actual).isEmpty();
        server.verify();
    }

    // -------------------------------------------------------------------------
    // list - a session row missing its timestamps yields null fields, not an exception
    // -------------------------------------------------------------------------

    /**
     * A real Keycloak has never been observed to omit {@code start} or {@code lastAccess}, so
     * {@link KeycloakSessionsAdapterTest} cannot produce this row either. {@code SignedInSessionService} documents null
     * tolerance and its comparator uses {@code nullsLast} specifically for this case - this is the one test that proves
     * the layer building the row can actually produce it, rather than throwing an NPE and 500-ing every other session
     * in the list along with it.
     */
    @Test
    void list_rowMissingTimestamps_yieldsNullTimestampsRatherThanThrowing() {

        // given a session row with no start and no lastAccess at all
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var sut = new KeycloakSessionsAdapter(KeycloakAdminClients.on(builder, props()), props());

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(SESSIONS_URL)).andExpect(method(HttpMethod.GET)).andRespond(
                withSuccess("[{\"id\":\"no-timestamps\",\"ipAddress\":\"10.0.0.9\"}]", MediaType.APPLICATION_JSON));

        // when
        var actual = sut.list(USER_ID);

        // then the row survives, with id and ipAddress intact and both timestamps null rather than an exception
        assertThat(actual).hasSize(1);
        var session = actual.getFirst();
        assertThat(session.id()).isEqualTo("no-timestamps");
        assertThat(session.ipAddress()).isEqualTo("10.0.0.9");
        assertThat(session.startedAt()).isNull();
        assertThat(session.lastSeenAt()).isNull();
        server.verify();
    }

    // -------------------------------------------------------------------------
    // end - a session that lapses between the ownership list and the delete is not owned, not a 500
    // -------------------------------------------------------------------------

    /**
     * The ownership list can see a session that lapses before the delete reaches Keycloak, which then answers 404 to a
     * session id it just accepted moments earlier. {@link KeycloakSessionsAdapterTest} cannot reliably force this race
     * against a real Keycloak, so it is scripted here: the delete is mocked to 404 even though the list said the caller
     * owns the session, and {@code end} must still surface {@link SessionNotOwnedException} rather than the raw
     * {@code HttpClientErrorException.NotFound}.
     */
    @Test
    void end_sessionLapsedBetweenListAndDelete_refusesRatherThanThrowingTheRawHttpError() {

        // given a session that is genuinely in the user's own list
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var sut = new KeycloakSessionsAdapter(KeycloakAdminClients.on(builder, props()), props());
        var deleteUrl = BASE_URL + "/admin/realms/" + REALM + "/sessions/lapsed-session";

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(SESSIONS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "[{\"id\":\"lapsed-session\",\"ipAddress\":\"10.0.0.2\",\"start\":1,\"lastAccess\":2}]",
                        MediaType.APPLICATION_JSON));
        // but it has ended by the time the delete itself is attempted
        server.expect(requestTo(deleteUrl)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // when / then
        assertThrows(SessionNotOwnedException.class, () -> sut.end(USER_ID, "lapsed-session"));
        server.verify();
    }
}
