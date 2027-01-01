package dev.axonia.hub.application;

import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.access.api.OrganizationOwners;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.CompanySpaces;
import dev.axonia.hub.domain.CommunityInvite;
import dev.axonia.hub.domain.InviteAccess;
import dev.axonia.hub.domain.InviteCodes;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import lombok.RequiredArgsConstructor;

/**
 * The one invite link of the current company. Everything that changes it holds the company's membership lock and reads
 * the switch and the link under it, so no two of them leave a second link or one that outlives the switch.
 */
@Service
@RequiredArgsConstructor
public class CompanyInvites {

    static final Duration LIFETIME = Duration.ofDays(7);

    private final CurrentCompany currentCompany;
    private final OrganizationRegistry organizations;
    private final CompanySpaces companySpaces;
    private final CommunityInviteStore inviteStore;
    private final InviteReset inviteReset;
    private final AuthorizationGate gate;
    private final OrganizationOwners owners;
    private final ClaimsReader claimsReader;
    private final Clock clock;

    @Transactional
    public void switchLinks(boolean enabled) {

        var company = currentCompany.require().id();
        if (!owners.callerHoldsOwnerRole(company)) {
            throw new ForbiddenException("Only an Owner can switch the invite links.");
        }
        organizations.lockMembership(company);
        companySpaces.switchInviteLinks(company, enabled);
        if (!enabled) {
            inviteReset.revokeAll(company);
        }
    }

    @Transactional(readOnly = true)
    public Optional<InviteLink> link() {

        var company = requireInviter();
        requireLinksOn(company);
        return liveLink(company);
    }

    @Transactional
    public InviteLink linkOrNew() {

        var company = requireInviter();
        organizations.lockMembership(company);
        requireLinksOn(company);
        return liveLink(company).orElseGet(() -> newLink(company));
    }

    @Transactional
    public InviteLink reset() {

        var company = requireInviter();
        organizations.lockMembership(company);
        requireLinksOn(company);
        return newLink(company);
    }

    private String requireInviter() {

        var company = currentCompany.require().id();
        gate.requirePermission(InviteAccess.WRITE);
        return company;
    }

    private void requireLinksOn(String company) {

        if (!companySpaces.of(company).inviteLinks()) {
            throw new ConflictException("invite_links_off", "Invite links are switched off in this company.");
        }
    }

    private Optional<InviteLink> liveLink(String company) {

        var now = clock.instant();
        return inviteStore.listNewestFirst(company).stream().filter(invite -> invite.isUsable(now)).findFirst()
                .map(InviteLink::from);
    }

    private InviteLink newLink(String company) {

        inviteReset.revokeAll(company);
        return InviteLink.from(inviteStore.add(CommunityInvite.builder().organizationId(company)
                .code(InviteCodes.next()).createdBy(claimsReader.read().userId())
                .expiresAt(clock.instant().truncatedTo(ChronoUnit.MILLIS).plus(LIFETIME)).useCount(0).build()));
    }
}
