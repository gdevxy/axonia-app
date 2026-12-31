package dev.axonia.broker.domain;

/**
 * An email domain an Organization has proved, and how far the proof reaches.
 *
 * <p>
 * A record in the domain's own zone speaks for the Organization, so it covers every connection the Organization has. A
 * directory speaks for the connection that signed in to it, and covers that one only.
 *
 * @param vouchedByConnectionId
 *            the connection whose directory vouched for the domain, null when a DNS record proved it
 */
public record ProvedDomain(String name, Long vouchedByConnectionId) {

    public static ProvedDomain byRecord(String name) {
        return new ProvedDomain(name, null);
    }

    public boolean isProvedByRecord() {
        return vouchedByConnectionId == null;
    }

    public boolean covers(Long connectionId) {
        return isProvedByRecord() || vouchedByConnectionId.equals(connectionId);
    }
}
