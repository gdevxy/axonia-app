package dev.axonia.identity.application;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import dev.axonia.identity.api.OrganizationMembershipView;
import dev.axonia.identity.api.spi.OrganizationCardLookSource;
import dev.axonia.identity.api.spi.OrganizationCardLookSource.CardLook;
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
 * Organization it belongs to. Rows are decorated through {@link OrganizationCardLookSource}, whose two reads are gated
 * differently and so are looked up independently: {@code lookFor} (badge, accent colour) is RLS-scoped to whichever
 * organization is ambiently active and never filters the membership list — an invisible row's look fields simply stay
 * {@code null} and the UI falls back to initials — while {@code kindFor} resolves for every membership regardless of
 * which one is active, so kind stays {@code null} only when the registry row genuinely does not exist.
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
        var memberships = source.membershipsFor(subject).stream().filter(m -> !past.contains(m.id())).toList();
        var ids = memberships.stream().map(m -> m.id()).toList();
        var looks = cardLookSource.lookFor(ids);
        var kinds = cardLookSource.kindFor(ids);
        return memberships.stream().map(m -> toView(m, looks.get(m.id()), kinds.get(m.id()))).sorted(BY_NAME_THEN_ID)
                .toList();
    }

    private static OrganizationMembershipView toView(OrganizationMembership m, CardLook look, String kind) {
        return new OrganizationMembershipView(m.id(), m.displayName(), look == null ? null : look.badgeUrl(),
                look == null ? null : look.accentColor(), kind);
    }
}
