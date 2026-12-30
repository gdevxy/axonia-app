package dev.axonia.onboarding.application.port.out;

import java.util.Optional;

/** What the community context answers about the caller in one community: nothing, or where they stand in it. */
public interface MembershipStanding {

    /** Empty when the caller is not a member of an active community of this name in the current Organization. */
    Optional<Standing> standingIn(String slug);

    record Standing(Long communityId, String organizationId, boolean organizer) {
    }
}
