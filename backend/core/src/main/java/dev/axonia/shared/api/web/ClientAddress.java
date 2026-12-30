package dev.axonia.shared.api.web;

import jakarta.servlet.http.HttpServletRequest;

import lombok.extern.slf4j.Slf4j;

/**
 * Who is calling, for the purpose of rate limiting.
 *
 * <p>
 * The address is read from the header our own edge stamps, never from {@code X-Forwarded-For}: a proxy appends to a
 * caller-supplied forwarded header rather than replacing it, so its leftmost entry is chosen by the caller. The edge
 * gate is what makes the stamp trustworthy - a request that did not come through the edge never reaches a limiter.
 *
 * <p>
 * The socket fallback exists for tests, not for the health probe: every caller of this class sits on a gated path, and
 * the exempt probe never reaches a limiter, so it never asks. In production, reaching the fallback means the edge
 * stopped stamping, which is why it logs.
 */
@Slf4j
public final class ClientAddress {

    public static final String HEADER = "X-Axonia-Client-Ip";

    private ClientAddress() {
    }

    public static String of(HttpServletRequest request) {

        var stamped = request.getHeader(HEADER);
        if (stamped == null || stamped.isBlank()) {
            log.warn("No client address stamp on {}; falling back to the socket address", request.getRequestURI());
            return request.getRemoteAddr();
        }
        return stamped.strip();
    }
}
