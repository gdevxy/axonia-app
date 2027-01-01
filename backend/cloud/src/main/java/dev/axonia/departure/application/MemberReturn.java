package dev.axonia.departure.application;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.AccessSeeding;
import dev.axonia.departure.api.MemberLetBackIn;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.application.port.out.ReturnStore;
import dev.axonia.identity.api.MemberActivation;
import dev.axonia.identity.api.UserDirectory.DirectoryUser;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import lombok.RequiredArgsConstructor;

/** The local half of letting somebody back in, a bean of its own so that it is one transaction. */
@Component
@RequiredArgsConstructor
class MemberReturn {

    private final DepartureStore departures;
    private final ReturnStore returns;
    private final CurrentDepartures current;
    private final OrganizationRegistry organizations;
    private final AccessSeeding access;
    private final MemberActivation activation;
    private final MemberProfile profile;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void letBackIn(String organizationId, String subject) {

        var organization = organizations.lockMembership(organizationId);
        if (current.reasonOf(organizationId, subject).isEmpty()) {
            return;
        }
        current.requireOwnerMayLetBackIn(organizationId, subject);
        departures.clear(organizationId, subject);
        returns.record(organizationId, subject);
        if (organization.kind() == OrganizationKind.HUB) {
            bindMember(organizationId, subject);
        }
        activation.reactivate(organizationId, subject);
        eventPublisher.publishEvent(new MemberLetBackIn(organizationId, subject));
    }

    /** In a hub the role is the membership, while a company holds its members at the identity provider. */
    private void bindMember(String organizationId, String subject) {

        access.bindMemberIfAbsent(organizationId, subject,
                profile.of(organizationId, subject).map(DirectoryUser::displayName).orElse(null));
    }
}
