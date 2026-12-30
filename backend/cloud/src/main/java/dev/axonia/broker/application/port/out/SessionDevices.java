package dev.axonia.broker.application.port.out;

import java.util.Collection;
import java.util.Map;

import dev.axonia.broker.domain.DeviceLabel;

/**
 * Outbound port for the device a session was reached from - the one fact about a signed-in session that the identity
 * provider does not hold and axonia has to observe for itself.
 *
 * <p>
 * Keycloak's admin session representation carries an address and two timestamps and nothing else; the device its own
 * account console shows is parsed from a user agent behind an API that would require handing every axonia access token
 * the run of a member's Keycloak account. So this port is fed from the requests axonia already serves, and what it
 * holds is a parsed label rather than a raw user agent.
 *
 * <p>
 * <b>Every method fails open.</b> A record that does not land, a read that answers nothing, and a forget that does not
 * happen are all survivable: the page renders, the session still ends, and the label reappears on the next request. No
 * implementation may propagate a store failure to a caller, because nothing on this page is worth failing for.
 */
public interface SessionDevices {

    /** Records, or refreshes, the device behind one identity-provider session id. */
    void record(String sessionId, DeviceLabel label);

    /** The labels held for those session ids, omitting every id nothing is held for. */
    Map<String, DeviceLabel> labels(Collection<String> sessionIds);

    /**
     * Drops the labels for sessions that have ended. Best-effort by construction, which is why the expiry each record
     * carries remains the actual guarantee rather than a backstop nobody relies on.
     */
    void forget(Collection<String> sessionIds);
}
