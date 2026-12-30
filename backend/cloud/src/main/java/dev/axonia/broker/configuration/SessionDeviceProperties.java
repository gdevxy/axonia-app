package dev.axonia.broker.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How long a recorded device outlives its last sighting.
 *
 * <p>
 * Set to the realm's {@code ssoSessionIdleTimeout} (60 days in both realm files) and refreshed on every write, so a
 * record lives exactly as long as the session it describes can. Divergence from the realm is harmless in both
 * directions and needs no alarm: a record outliving its session is unreachable, because reads only ever ask for ids
 * Keycloak has just returned, and one expiring early costs a row its label until that session's next request. Neither
 * can produce a wrong label, which is the only failure that would matter here.
 */
@ConfigurationProperties(prefix = "axonia.identity.session-device")
public record SessionDeviceProperties(Duration ttl) {
}
