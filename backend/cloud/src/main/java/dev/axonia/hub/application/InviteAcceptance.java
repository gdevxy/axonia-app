package dev.axonia.hub.application;

import org.springframework.stereotype.Service;

import dev.axonia.hub.application.LiveInvites.LiveInvite;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/** Follows an invite link for whoever is signed in, into a community or a company. */
@Service
@RequiredArgsConstructor
public class InviteAcceptance {

    private final LiveInvites liveInvites;
    private final HubService hubService;
    private final CompanyJoining companyJoining;
    private final JoiningInTwoSteps joining;
    private final ClaimsReader claimsReader;

    public AcceptedInvite accept(String code, String communitySlug) {

        var subject = claimsReader.read().userId();
        var live = liveInvites.requireFor(code, subject);
        return live.organization().kind() == OrganizationKind.HUB
                ? AcceptedInvite.of(hubService.acceptInvite(code))
                : joinCompany(live, subject, communitySlug);
    }

    private AcceptedInvite joinCompany(LiveInvite live, String subject, String communitySlug) {

        var company = live.organization();
        var community = OrganizationScope.runAs(company.id(), () -> joining.join(company.id(), subject,
                () -> companyJoining.join(live.invite(), subject, communitySlug), LiveInvites::notFound));
        return AcceptedInvite.builder().id(company.id()).name(company.name()).kind(company.kind())
                .communitySlug(community).build();
    }
}
