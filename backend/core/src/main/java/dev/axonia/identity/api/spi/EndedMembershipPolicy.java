package dev.axonia.identity.api.spi;

import java.util.Set;

/**
 * Whose membership of an Organization has ended, whatever a directory says about their profile meanwhile. Any
 * contributor may say so; where none does, nobody's has. Asked under the scope of that Organization, and inside the
 * caller's transaction where there is one.
 */
public interface EndedMembershipPolicy {

    boolean hasEnded(String organizationId, String subject);

    Set<String> endedIn(String organizationId);
}
