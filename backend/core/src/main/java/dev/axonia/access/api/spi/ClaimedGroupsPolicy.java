package dev.axonia.access.api.spi;

import java.util.List;

/**
 * Which of the groups a token claims count in the Organization it acts in, by the names role bindings use.
 *
 * <p>
 * The claim as it is, when nobody contributes: a deployment trusting one issuer directly has nothing to tell apart.
 * Contributed policies apply one after another, each to what the one before it kept.
 */
public interface ClaimedGroupsPolicy {

    List<String> counting(String organizationId, List<String> claimed);
}
