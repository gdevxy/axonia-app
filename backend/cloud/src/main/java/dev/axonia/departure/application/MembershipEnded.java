package dev.axonia.departure.application;

/** Somebody is out, for whatever reason. The identity provider hears of it once the transaction has committed. */
public record MembershipEnded(String organizationId, String subject) {
}
