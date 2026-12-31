package dev.axonia.hub.adapter.out.privacy;

import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.broker.api.AccountOwnership;
import dev.axonia.identity.api.MemberActivation;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.Organizations;
import dev.axonia.privacy.api.spi.MemberDataRightsPolicy;
import dev.axonia.privacy.api.spi.PersonRights;
import lombok.RequiredArgsConstructor;

/**
 * Data rights follow the person's way in. Every member of a hub exercises their own. In a company a member does when
 * they own their account and that company does not vouch for it as well, because a company that vouches answers for its
 * own part. Once the membership is over, only the vouching still counts.
 *
 * <p>
 * Only a hub offers no whole-Organization export: its Owner already gets everything it holds by leaving it.
 */
@Component
@RequiredArgsConstructor
class HubMemberDataRightsPolicy implements MemberDataRightsPolicy {

    private final Organizations organizations;
    private final AccountOwnership ownership;
    private final MemberActivation members;

    @Override
    public Optional<PersonRights> rightsOf(String subject) {

        return Optional.of(new Rights(subject, ownership.of(subject)));
    }

    @Override
    public Optional<Boolean> exportedByTheOrganization(String organizationId) {

        return kindOf(organizationId).map(OrganizationKind.ENTERPRISE::equals);
    }

    private Optional<OrganizationKind> kindOf(String organizationId) {

        return organizations.byId(organizationId).map(Organization::kind);
    }

    private boolean isCompany(String organizationId) {

        return kindOf(organizationId).filter(OrganizationKind.ENTERPRISE::equals).isPresent();
    }

    private boolean isHub(String organizationId) {

        return kindOf(organizationId).filter(OrganizationKind.HUB::equals).isPresent();
    }

    @RequiredArgsConstructor
    private final class Rights implements PersonRights {

        private final String subject;
        private final AccountOwnership.Account account;

        @Override
        public boolean ownsAccount() {

            return account.ownedByPerson();
        }

        @Override
        public boolean exercisedIn(String organizationId) {

            return isHub(organizationId)
                    || isCompany(organizationId) && !account.vouchedBy(organizationId) && account.ownedByPerson();
        }

        @Override
        public boolean membershipEndedIn(String organizationId) {

            return isCompany(organizationId) && members.isDeactivatedByDirectory(organizationId, subject);
        }

        @Override
        public boolean erasedAfterLeaving(String organizationId) {

            return isHub(organizationId) || isCompany(organizationId) && !account.vouchedBy(organizationId);
        }
    }
}
