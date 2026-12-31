package dev.axonia.identity.api;

import java.util.Collection;
import java.util.Set;

/**
 * Turns a person's profile off and on again within one Organization, for a product feature rather than a directory.
 * Every call joins the caller's transaction, and only {@link #ensureProfile} creates one.
 */
public interface MemberActivation {

    /**
     * Gives somebody who belongs here but has not visited yet a profile that is off, so that the people list shows them
     * once they are out. {@code name} is what they were known by here, or null.
     */
    void ensureProfile(String organizationId, String userId, String name);

    /** Publishes {@link MemberDeactivated} when the person was active. */
    void deactivate(String organizationId, String userId);

    /** Whoever a directory manages too, so the caller asks first whose decision it is. */
    void reactivate(String organizationId, String userId);

    /**
     * Whether a directory decides about this person: it pushed them, or holds them in one of its groups. Signing in
     * through a company login alone does not count.
     */
    boolean isDirectoryManaged(String organizationId, String userId);

    /** Whether a directory can still write here: it holds a key that is neither revoked nor expired. */
    boolean isDirectoryConnected(String organizationId);

    /** Whose profile is on, also where their membership has ended. */
    Set<String> switchedOnAmong(String organizationId, Collection<String> userIds);

    /**
     * Whether a directory that manages this person has switched them off here, which ends their membership although the
     * identity provider may still list it.
     */
    boolean isDeactivatedByDirectory(String organizationId, String userId);
}
