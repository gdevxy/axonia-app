package dev.axonia.broker.adapter.in.web;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import dev.axonia.SteppableClock;
import dev.axonia.broker.application.SessionDeviceRecorder;
import dev.axonia.broker.application.port.out.SessionDevices;
import dev.axonia.broker.domain.DeviceLabel;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.shared.api.cache.RecentlySeen;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A stateful fake rather than a mock: every assertion here is about what ended up recorded, so the recording is the
 * thing worth holding.
 */
class SessionDeviceFilterTest {

    private static final String CHROME = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36";

    private final List<Map.Entry<String, DeviceLabel>> recorded = new ArrayList<>();
    private final SessionDevices devices = new SessionDevices() {
        @Override
        public void record(String sessionId, DeviceLabel label) {
            recorded.add(Map.entry(sessionId, label));
        }

        @Override
        public Map<String, DeviceLabel> labels(java.util.Collection<String> sessionIds) {
            return Map.of();
        }

        @Override
        public void forget(java.util.Collection<String> sessionIds) {
            // nothing to do: this suite only asserts on what was recorded
        }
    };

    private final SteppableClock clock = new SteppableClock(Instant.parse("2026-10-01T08:00:00Z"));

    private String sid = "session-a";
    private SessionDeviceFilter filter;

    @BeforeEach
    void setUp() {

        var recorder = new SessionDeviceRecorder(devices,
                new RecentlySeen(SessionDeviceRecorder.RESEEN_AFTER, SessionDeviceRecorder.MAX_CACHE_SIZE, clock));
        filter = new SessionDeviceFilter(recorder, () -> IdentityClaims.builder().userId("user-a").sid(sid).build());
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void signIn(Map<String, Object> claims) {

        var jwt = Jwt.withTokenValue("token").header("alg", "none").claims(all -> all.putAll(claims)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private void request(String uri, String userAgent) throws Exception {

        var request = new MockHttpServletRequest("GET", uri);
        if (userAgent != null) {
            request.addHeader("User-Agent", userAgent);
        }
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    }

    @Test
    void recordsTheDeviceOfAnAuthenticatedCaller() throws Exception {

        signIn(Map.of("sub", "user-a", "sid", "session-a"));

        request("/axonia/me/sessions", CHROME);

        assertThat(recorded).containsExactly(Map.entry("session-a", new DeviceLabel("Chrome on macOS")));
    }

    @Test
    void recordsOncePerWindowRatherThanOncePerRequest() throws Exception {

        signIn(Map.of("sub", "user-a", "sid", "session-a"));

        request("/axonia/me/sessions", CHROME);
        request("/axonia/me/sessions", CHROME);
        request("/axonia/communities", CHROME);

        assertThat(recorded).hasSize(1);
    }

    @Test
    void recordsAgainOnceTheWindowHasPassed() throws Exception {

        signIn(Map.of("sub", "user-a", "sid", "session-a"));
        request("/axonia/me/sessions", CHROME);

        clock.advance(SessionDeviceRecorder.RESEEN_AFTER);
        request("/axonia/me/sessions", CHROME);

        assertThat(recorded).hasSize(2);
    }

    @Test
    void recordsNothingForAnAnonymousCaller() throws Exception {

        request("/axonia/me/sessions", CHROME);

        assertThat(recorded).isEmpty();
    }

    @Test
    void recordsNothingOnAPublicPath() throws Exception {

        signIn(Map.of("sub", "user-a", "sid", "session-a"));

        request("/public/calendar/abc", CHROME);

        assertThat(recorded).isEmpty();
    }

    @Test
    void recordsNothingForATokenWithNoSessionOfItsOwn() throws Exception {

        sid = null;
        signIn(Map.of("sub", "user-a"));

        request("/axonia/me/sessions", CHROME);

        assertThat(recorded).isEmpty();
    }

    @Test
    void recordsNothingItCannotRead() throws Exception {

        signIn(Map.of("sub", "user-a", "sid", "session-a"));

        request("/axonia/me/sessions", "curl/8.7.1");

        assertThat(recorded).isEmpty();
    }

    @Test
    void holdsTheWindowEvenWhenItLearnedNothing() throws Exception {

        // An unreadable user agent is a stable fact about the caller, not a transient failure - it must still
        // consume the debounce window, or every request from that caller re-attempts the read for nothing. This
        // assumes one client per session: a personal access token carries no sid, so it never reaches this path
        // today, but a future session-bearing client that mixes an unreadable agent
        // with a readable one across requests would find its debounce window spent on the wrong reading.
        signIn(Map.of("sub", "user-a", "sid", "session-a"));

        request("/axonia/me/sessions", "curl/8.7.1");
        request("/axonia/me/sessions", CHROME);

        assertThat(recorded).isEmpty();
    }
}
