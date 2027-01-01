package dev.axonia.broker.application;

import org.springframework.stereotype.Component;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.PasswordCredentials;
import dev.axonia.identity.api.spi.IdentityAccounts;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.shared.api.tenancy.SubjectScope;
import lombok.RequiredArgsConstructor;

/**
 * What becomes of an account when the company it came through goes. It goes along only when nothing else is left of it:
 * no way in and no other membership. Every answer is read live, and one that cannot be read stops it.
 */
@Component
@RequiredArgsConstructor
class ClosingAccounts {

    private final MemberIdentityLinks identityLinks;
    private final PasswordCredentials passwords;
    private final OrganizationMembershipSource memberships;
    private final AccountDataErasure erasure;
    private final IdentityAccounts identityAccounts;
    private final IdentityOrganizations identityOrganizations;

    void settle(String organizationId, String subject) {

        if (outlives(organizationId, subject)) {
            identityOrganizations.removeMember(organizationId, subject);
            return;
        }
        SubjectScope.runAs(subject, () -> erasure.erase(subject));
        identityAccounts.deleteAccount(subject);
    }

    private boolean outlives(String organizationId, String subject) {

        return !identityLinks.federatedIdentitiesOf(subject).isEmpty() || passwords.hasPassword(subject) || memberships
                .membershipsFor(subject).stream().anyMatch(membership -> !membership.id().equals(organizationId));
    }
}
