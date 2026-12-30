package dev.axonia.broker.adapter.in.web;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.broker.application.SignedInSessionService;
import dev.axonia.broker.domain.SessionNotOwnedException;
import dev.axonia.broker.domain.SignedInSession;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.shared.api.ratelimit.RateLimitDecision;
import dev.axonia.shared.api.web.ClientAddress;
import tools.jackson.core.JacksonException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The IDOR requirement this controller exists to close: no route here accepts a user id from the caller. There is no
 * path variable, query parameter, request body field, or header for one anywhere below - {@link #claimsReader} is the
 * only source {@link SignedInSessionController} ever reads a user id from, and it is mocked here precisely so every
 * test controls it directly. {@link #list_isScopedToWhateverClaimsReaderReportsAndIgnoresAnyUserIdTheCallerSends} and
 * {@link #list_aDifferentCallerSeesADifferentList} prove the controller passes exactly that value to the port and
 * nothing else, however the caller tries to override it; {@code JwtClaimsReaderTest} is what proves that value is
 * always the token's own {@code sub} in the real, unmocked wiring.
 *
 * <p>
 * Marking the current row, naming it by device, and sorting the list are {@link SignedInSessionService}'s decisions
 * now, covered by {@code SignedInSessionServiceTest}; this slice only proves the controller reads the caller's claims
 * and forwards them unchanged, and returns whatever the service answers with.
 */
@WebMvcTest(controllers = SignedInSessionController.class)
class SignedInSessionControllerTest extends ControllerTestSupport {

    private static final Instant OLDER = Instant.parse("2026-08-27T10:00:00Z");
    private static final Instant NEWER = Instant.parse("2026-08-29T10:00:00Z");

    private static final SignedInSession SESSION_A = SignedInSession.builder().id("session-a").ipAddress("203.0.113.1")
            .startedAt(OLDER).lastSeenAt(OLDER).build();
    private static final SignedInSession SESSION_B = SignedInSession.builder().id("session-b").ipAddress("203.0.113.2")
            .startedAt(OLDER).lastSeenAt(NEWER).build();

    @MockitoBean
    private SignedInSessionService signedInSessions;

    @MockitoBean
    private ClaimsReader claimsReader;

    @MockitoBean
    private SignedInSessionRevokeRateLimiter revokeRateLimiter;

    @BeforeEach
    void setUp() {

        when(claimsReader.read())
                .thenReturn(IdentityClaims.builder().userId(DEFAULT_TEST_USER).sid("session-b").build());
        when(revokeRateLimiter.allow(any())).thenReturn(RateLimitDecision.allow());
    }

    @Test
    void list_returnsExactlyWhatTheServiceAnswersWith() throws JacksonException {

        // given
        when(signedInSessions.forMember(DEFAULT_TEST_USER, "session-b")).thenReturn(List.of(SESSION_B, SESSION_A));

        // when
        var actual = mvc.get().uri("/axonia/me/sessions");

        // then - the controller does not re-order or re-mark anything; that is the service's job
        actual.assertThat().hasStatusOk().bodyJson()
                .isEqualTo(jsonMapper.writeValueAsString(List.of(SESSION_B, SESSION_A)));
    }

    @Test
    void list_isScopedToWhateverClaimsReaderReportsAndIgnoresAnyUserIdTheCallerSends() {

        // given - the caller tries to supply a user id via a query parameter the controller declares no binding for
        when(signedInSessions.forMember(DEFAULT_TEST_USER, "session-b")).thenReturn(List.of(SESSION_A));

        // when
        var actual = mvc.get().uri("/axonia/me/sessions?userId=stranger");

        // then - the service is asked for the ClaimsReader-reported user, never the one the query string named
        actual.assertThat().hasStatusOk();
        verify(signedInSessions).forMember(DEFAULT_TEST_USER, "session-b");
        verify(signedInSessions, never()).forMember("stranger", "session-b");
    }

    @Test
    void list_aDifferentCallerSeesADifferentList() throws JacksonException {

        // given/when/then - a request is only actually dispatched once a terminal assertion runs, so each half below
        // is asserted before the mocks are re-stubbed for the other subject, rather than building both requests first
        when(signedInSessions.forMember(DEFAULT_TEST_USER, "session-b")).thenReturn(List.of(SESSION_A));
        mvc.get().uri("/axonia/me/sessions").assertThat().hasStatusOk().bodyJson()
                .isEqualTo(jsonMapper.writeValueAsString(List.of(SESSION_A)));

        when(claimsReader.read()).thenReturn(IdentityClaims.builder().userId("someone-else").build());
        when(signedInSessions.forMember("someone-else", null)).thenReturn(List.of(SESSION_B));
        mvc.get().uri("/axonia/me/sessions").assertThat().hasStatusOk().bodyJson()
                .isEqualTo(jsonMapper.writeValueAsString(List.of(SESSION_B)));
    }

    @Test
    void end_isScopedToWhateverClaimsReaderReports() {

        // when
        var actual = mvc.delete().uri("/axonia/me/sessions/session-a");

        // then
        actual.assertThat().hasStatus(204);
        verify(signedInSessions).end(DEFAULT_TEST_USER, "session-a");
    }

    @Test
    void end_readsTheClientAddressFromTheEdgeStampedHeaderForTheBudgetCheck() {

        // when
        mvc.delete().uri("/axonia/me/sessions/session-a").header(ClientAddress.HEADER, "203.0.113.9").assertThat()
                .hasStatus(204);

        // then
        verify(revokeRateLimiter).allow("203.0.113.9");
    }

    @Test
    void end_whenTheSessionIsNotOwned_returns404() {

        // given - SessionNotOwnedException is raised identically whether the session belongs to someone else or does
        // not exist at all
        doThrow(SessionNotOwnedException.of("session-x")).when(signedInSessions).end(DEFAULT_TEST_USER, "session-x");

        // when
        var actual = mvc.delete().uri("/axonia/me/sessions/session-x");

        // then
        actual.assertThat().hasStatus(404);
    }

    @Test
    void end_beyondTheBudget_returns429WithARetryAfterAndNeverCallsThePort() {

        // given
        when(revokeRateLimiter.allow(any())).thenReturn(RateLimitDecision.refused(Duration.ofSeconds(15)));

        // when
        var actual = mvc.delete().uri("/axonia/me/sessions/session-a");

        // then
        actual.assertThat().hasStatus(429).headers().hasValue("Retry-After", "15");
        verify(signedInSessions, never()).end(any(), any());
    }

    @Test
    void endAll_endsEveryOneOfTheCallersSessions() {

        // when
        var actual = mvc.delete().uri("/axonia/me/sessions");

        // then - including the caller's own current session; that is the documented, deliberate behaviour
        actual.assertThat().hasStatus(204);
        verify(signedInSessions).endAll(DEFAULT_TEST_USER);
    }

    @Test
    void endAll_beyondTheBudget_returns429AndNeverCallsThePort() {

        // given
        when(revokeRateLimiter.allow(any())).thenReturn(RateLimitDecision.refused(Duration.ofSeconds(9)));

        // when
        var actual = mvc.delete().uri("/axonia/me/sessions");

        // then
        actual.assertThat().hasStatus(429).headers().hasValue("Retry-After", "9");
        verify(signedInSessions, never()).endAll(any());
    }
}
