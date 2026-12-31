package dev.axonia.identity.api;

/**
 * The one answer to whether somebody is out of an Organization: their membership has ended, or their profile is off.
 * Asked under the scope of that Organization. {@link UserDirectory} gives the same answer for many people at once.
 */
@FunctionalInterface
public interface MemberPresence {

    enum Presence {
        IN, OUT,
        /** Nobody here is known by this subject. */
        UNKNOWN
    }

    Presence of(String organizationId, String userId);

    default boolean isOut(String organizationId, String userId) {

        return of(organizationId, userId) == Presence.OUT;
    }
}
