package dev.axonia.departure.api;

import lombok.Builder;

/** One person put out of an Organization by an Owner, {@code removedBy}, who is checked and never recorded. */
@Builder
public record Removal(String organizationId, String subject, String removedBy, boolean resetInvites) {
}
