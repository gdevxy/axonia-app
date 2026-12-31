package dev.axonia.departure.application;

/** The directory took somebody out or back in. The identity provider hears of it once the transaction has committed. */
public record IdentityMembershipOutdated(String organizationId, String subject) {
}
