package dev.axonia.departure.application.port.out;

/** One change at a time to what the identity provider holds about one person in one Organization. */
public interface MemberIdentityLock {

    /** Waits for its turn, which lasts until the surrounding transaction ends. */
    void lock(String organizationId, String subject);
}
