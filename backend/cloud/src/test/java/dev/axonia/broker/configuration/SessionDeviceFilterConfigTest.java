package dev.axonia.broker.configuration;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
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

import static org.assertj.core.api.Assertions.assertThat;

class SessionDeviceFilterConfigTest {

    private static final String CHROME = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36";

    private final List<String> recorded = new ArrayList<>();
    private final SessionDevices devices = new SessionDevices() {
        @Override
        public void record(String sessionId, DeviceLabel label) {
            recorded.add(sessionId);
        }

        @Override
        public Map<String, DeviceLabel> labels(Collection<String> sessionIds) {
            return Map.of();
        }

        @Override
        public void forget(Collection<String> sessionIds) {
            // nothing to do: this suite only asserts on what was recorded
        }
    };

    private final SteppableClock clock = new SteppableClock(Instant.parse("2026-10-01T08:00:00Z"));

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void handsTheFilterTheApplicationClock() throws Exception {

        // given
        var jwt = Jwt.withTokenValue("token").header("alg", "none").claim("sub", "user-a").claim("sid", "session-a")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        var sut = new SessionDeviceFilterConfig().sessionDeviceFilter(devices,
                () -> IdentityClaims.builder().userId("user-a").sid("session-a").build(), clock).getFilter();

        // when
        sut.doFilter(request(), new MockHttpServletResponse(), new MockFilterChain());
        sut.doFilter(request(), new MockHttpServletResponse(), new MockFilterChain());
        assertThat(recorded).hasSize(1);
        clock.advance(SessionDeviceRecorder.RESEEN_AFTER);
        sut.doFilter(request(), new MockHttpServletResponse(), new MockFilterChain());

        // then
        assertThat(recorded).hasSize(2);
    }

    private static MockHttpServletRequest request() {

        var request = new MockHttpServletRequest("GET", "/axonia/me/sessions");
        request.addHeader("User-Agent", CHROME);
        return request;
    }
}
