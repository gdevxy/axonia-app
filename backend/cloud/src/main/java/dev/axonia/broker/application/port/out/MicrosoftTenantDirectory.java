package dev.axonia.broker.application.port.out;

import java.util.Optional;

/**
 * Outbound port for the question "which Microsoft directory owns this domain?".
 *
 * <p>
 * Microsoft answers it unauthenticated, from its own OpenID discovery endpoint, and refuses a domain that belongs to no
 * tenant. That refusal is the whole discriminating power of the proof this port serves, so an implementation must
 * answer an unknown domain with an empty Optional and must never let a transport failure read as an answer either way.
 *
 * <p>
 * The domain is chosen by whoever is claiming it, so every implementation bounds how long a lookup may take, for the
 * reason {@link TxtRecords} gives.
 */
public interface MicrosoftTenantDirectory {

    /**
     * The directory id Microsoft says owns {@code domain}, or empty when it owns none, the answer cannot be parsed, or
     * the lookup could not be completed. Never null.
     */
    Optional<String> tenantOf(String domain);
}
