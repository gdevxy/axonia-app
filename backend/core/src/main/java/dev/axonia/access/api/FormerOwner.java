package dev.axonia.access.api;

/** Somebody who gave up the Owner role of an Organization, as {@link OrganizationOwners#reinstate} needs them. */
public record FormerOwner(String organizationId, String subject, String label) {
}
