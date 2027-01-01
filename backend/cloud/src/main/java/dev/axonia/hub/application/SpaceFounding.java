package dev.axonia.hub.application;

import java.util.function.Supplier;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.IdentityOrganizationRemovals;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.hub.application.SpaceOpening.NewSpace;
import lombok.RequiredArgsConstructor;

/**
 * The transaction a community or a company is founded in. The owner becomes a member at the identity provider last and
 * before the commit, so nothing is ever founded that its owner cannot enter.
 */
@Component
@RequiredArgsConstructor
class SpaceFounding {

    private final OwnedSpacesLimit limit;
    private final IdentityOrganizationRemovals removals;
    private final IdentityOrganizations identityOrganizations;

    @Transactional
    public <T> T found(NewSpace space, String identityId, Supplier<T> local) {

        limit.requireRoomUntilCommit(space.owner());
        if (!removals.withdraw(space.organizationId())) {
            throw new IllegalStateException("Opening " + space.organizationId() + " took too long and was given up");
        }
        var founded = local.get();
        identityOrganizations.addMember(identityId, space.owner());
        return founded;
    }
}
