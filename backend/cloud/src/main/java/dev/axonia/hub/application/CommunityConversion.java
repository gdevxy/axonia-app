package dev.axonia.hub.application;

import java.util.List;

import org.springframework.stereotype.Service;

import dev.axonia.access.api.OrganizationOwners;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.departure.api.IdentityMembership;
import dev.axonia.hub.application.ConversionTransaction.Conversion;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;
import dev.axonia.shared.api.security.CurrentToken;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Turns the community its Owner stands in into a company. The identity provider is asked who belongs before anything is
 * held here, so that a failure there changes nothing, and is told the outcome once all of it is saved. What it misses
 * then does not undo the conversion. Deliberately not transactional: {@link ConversionTransaction} is.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommunityConversion {

    private final Organizations organizations;
    private final OrganizationOwners owners;
    private final ConversionTransaction transaction;
    private final IdentityOrganizations identityOrganizations;
    private final IdentityMembership identityMembership;
    private final CompanyNameAtIdentityProvider nameAtIdentityProvider;

    public ConversionPreview preview(String id) {

        requireOwnedCommunity(id);
        return transaction.preview(id);
    }

    public OpenedCompany convert(String id, ConversionRequest request) {

        requireOwnedCommunity(id);
        var caller = CurrentToken.subject();
        requireRemovable(request, caller);
        var converted = transaction.convert(Conversion.builder().community(id).name(request.companyName().strip())
                .caller(caller).seen(request.seen()).removed(request.removed())
                .knownToIdentityProvider(knownToIdentityProvider(id)).build());
        nameAtIdentityProvider.tell(id, converted.company().name());
        identityMembership.passOn(id, converted.out());
        return converted.company();
    }

    private List<String> knownToIdentityProvider(String id) {

        try {
            return List.copyOf(identityOrganizations.memberSubjects(id));
        } catch (RuntimeException ex) {
            log.warn("The identity provider could not say who belongs to Organization '{}', so it stays a community",
                    id, ex);
            throw new MembersUnreadableException(ex);
        }
    }

    private void requireOwnedCommunity(String id) {

        var current = organizations.current();
        if (!current.id().equals(id) || current.kind() != OrganizationKind.HUB) {
            throw new NotFoundException("Community not found: " + id);
        }
        if (!owners.callerHoldsOwnerRole(id)) {
            throw new ForbiddenException("Only an Owner can turn a community into a company.");
        }
    }

    private static void requireRemovable(ConversionRequest request, String caller) {

        if (request.removed().contains(caller)) {
            throw new ValidationException("cannot_remove_self", "Owners cannot remove themselves.");
        }
        if (!request.seen().containsAll(request.removed())) {
            throw new ValidationException("removed_not_seen", "Only members who were seen can be removed.");
        }
    }
}
