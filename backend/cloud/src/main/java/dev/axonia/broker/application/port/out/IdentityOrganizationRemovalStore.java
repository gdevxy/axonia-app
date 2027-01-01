package dev.axonia.broker.application.port.out;

import java.time.Instant;
import java.util.List;

/** Which Organizations still have to go at the identity provider. All but {@link #dueBy} runs under their scope. */
public interface IdentityOrganizationRemovalStore {

    void add(String organizationId, Instant dueAt);

    /** False when there is none, or when it has begun. */
    boolean removeUnlessBegun(String organizationId);

    /** False when there is none. Beginning again is harmless. */
    boolean begin(String organizationId, Instant at);

    void remove(String organizationId);

    /** Across every Organization, the longest waiting first. */
    List<String> dueBy(Instant now);
}
