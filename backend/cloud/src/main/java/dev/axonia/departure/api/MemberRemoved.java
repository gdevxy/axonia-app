package dev.axonia.departure.api;

/** An Owner put somebody out. Published inside the removing transaction, again when the removal is repeated. */
public record MemberRemoved(String organizationId, String subject, boolean resetInvites) {
}
