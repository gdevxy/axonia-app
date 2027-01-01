package dev.axonia.departure.api;

/** Somebody no longer belongs to an Organization. Published inside the ending transaction, whoever decided it. */
public record MembershipEnded(String organizationId, String subject) {
}
