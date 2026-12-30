package dev.axonia.onboarding.adapter.out.community;

import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.community.api.Memberships;
import dev.axonia.onboarding.application.port.out.MembershipStanding;
import dev.axonia.shared.api.security.CurrentToken;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class MembershipStandingAdapter implements MembershipStanding {

    private final Memberships memberships;

    @Override
    public Optional<Standing> standingIn(String slug) {

        return CurrentToken.resolvedOrganization().flatMap(organizationId -> standingIn(organizationId, slug));
    }

    private Optional<Standing> standingIn(String organizationId, String slug) {

        var subject = CurrentToken.subject();
        return memberships.activeCommunitiesOf(organizationId, subject).stream()
                .filter(community -> community.slug().equals(slug)).findFirst()
                .map(community -> new Standing(community.id(), organizationId,
                        memberships.isOrganizer(community.id(), subject)));
    }
}
