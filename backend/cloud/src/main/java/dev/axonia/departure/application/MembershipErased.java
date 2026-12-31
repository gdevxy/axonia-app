package dev.axonia.departure.application;

/** Everything about somebody in an Organization is erased, the record of their departure included. */
public record MembershipErased(String organizationId, String subject) {
}
