package dev.axonia.departure.domain;

import lombok.Builder;

/** What an Owner needs to know before removing somebody or letting them back in. */
@Builder
public record MembershipStanding(MembershipState state, boolean directoryManaged, boolean lastOwner,
        boolean resettableInvites) {
}
