package dev.axonia.identity.application;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import dev.axonia.identity.api.OrganizationMembershipView;
import dev.axonia.identity.api.spi.OrganizationCardLookSource;
import dev.axonia.identity.api.spi.OrganizationCardLookSource.CardLook;
import dev.axonia.identity.api.spi.OrganizationCardLookSource.RegisteredOrganization;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.identity.api.spi.PastMemberships;
import dev.axonia.shared.api.security.CurrentToken;
import lombok.RequiredArgsConstructor;

/**
 * Lists the Organizations the caller's identity can switch into.
 *
 * <p>
 * This authorizes on the caller's {@code sub} <strong>only</strong>: it deliberately never reads the active {@code org}
 * claim, so an Org-scoped token (or a token carrying no {@code org} claim at all) can still enumerate every peer
 * Organization it belongs to. The identity provider says which those are and nothing else: name and kind are the
 * registry's, and an Organization the registry does not hold is left out, because its deletion may still be on its way
 * to the identity provider. {@code lookFor} (badge, accent colour) is RLS-scoped to whichever organization is ambiently
 * active and never filters the list: an invisible row's look fields simply stay {@code null} and the UI falls back to
 * initials.
 *
 * <p>
 * An Organization the person is out of is hidden even while the identity provider still lists it, because it learns of
 * a departure only afterwards.
 */
@Service
@RequiredArgsConstructor
public class MyOrganizationsService {

    private static final Comparator<OrganizationMembershipView> BY_NAME_THEN_ID = Comparator
            .comparing(OrganizationMembershipView::name).thenComparing(OrganizationMembershipView::id);

    private final OrganizationMembershipSource source;
    private final OrganizationCardLookSource cardLookSource;
    private final List<PastMemberships> pastMemberships;

    /** The caller's switchable Organizations, sorted by name then id. */
    public List<OrganizationMembershipView> myOrganizations() {
        var subject = CurrentToken.subject();
        var past = pastMemberships.stream().flatMap(known -> known.of(subject).stream()).collect(Collectors.toSet());
        var ids = source.membershipsFor(subject).stream().map(OrganizationMembership::id)
                .filter(id -> !past.contains(id)).toList();
        var looks = cardLookSource.lookFor(ids);
        return cardLookSource.registered(ids).entrySet().stream()
                .map(entry -> toView(entry.getKey(), entry.getValue(), looks.get(entry.getKey())))
                .sorted(BY_NAME_THEN_ID).toList();
    }

    private static OrganizationMembershipView toView(String id, RegisteredOrganization organization, CardLook look) {
        return new OrganizationMembershipView(id, organization.name(), look == null ? null : look.badgeUrl(),
                look == null ? null : look.accentColor(), organization.kind());
    }
}
