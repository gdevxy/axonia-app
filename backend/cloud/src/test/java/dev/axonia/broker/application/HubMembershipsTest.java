package dev.axonia.broker.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationLifecycleState;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.tenancy.ProvisioningAuthentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HubMembershipsTest {

    @Mock
    private OrganizationMembershipSource memberships;

    @Mock
    private OrganizationRegistry registry;

    private final List<String> pastMemberships = new ArrayList<>();

    private HubMemberships sut;

    @BeforeEach
    void setUp() {

        sut = new HubMemberships(memberships, registry, List.of(subject -> pastMemberships));
    }

    @Test
    void belongsToAHub_whenAnyMembershipIsAHubs() {

        // given
        givenMemberships(Map.of("acme", OrganizationKind.ENTERPRISE, "z-hub", OrganizationKind.HUB));

        // when / then
        assertThat(sut.belongsToAHub("alice-sub")).isTrue();
    }

    @Test
    void doesNotBelongToAHub_whenEveryMembershipIsAnEnterprises() {

        // given
        givenMemberships(Map.of("acme", OrganizationKind.ENTERPRISE, "globex", OrganizationKind.ENTERPRISE));

        // when / then
        assertThat(sut.belongsToAHub("alice-sub")).isFalse();
    }

    @Test
    void doesNotBelongToAHub_whenThereIsNoMembership() {

        // given
        givenMemberships(Map.of());

        // when / then
        assertThat(sut.belongsToAHub("alice-sub")).isFalse();
    }

    /** The identity provider may list a hub somebody is out of until it has heard of it. */
    @Test
    void doesNotBelongToAHub_whenTheOnlyHubIsStillListedThoughLeft() {

        // given
        when(memberships.membershipsFor("alice-sub")).thenReturn(List.of(new OrganizationMembership("a-hub", "Hub")));
        pastMemberships.add("a-hub");

        // when / then
        assertThat(sut.belongsToAHub("alice-sub")).isFalse();
    }

    /** A membership whose Organization the registry does not hold is of neither kind. */
    @Test
    void doesNotBelongToAHub_whenNoMembershipsKindIsKnown() {

        // given
        when(memberships.membershipsFor("alice-sub")).thenReturn(List.of(new OrganizationMembership("gone", "Gone")));
        when(registry.organization("gone")).thenReturn(Optional.empty());

        // when / then
        assertThat(sut.belongsToAHub("alice-sub")).isFalse();
    }

    /** The sign-in names no Organization, so each kind is read inside the scope of the one it belongs to. */
    @Test
    void readsEachMembershipsKindInsideThatOrganizationsOwnScope() {

        // given
        when(memberships.membershipsFor("alice-sub")).thenReturn(List.of(new OrganizationMembership("a-hub", "Hub")));
        when(registry.organization("a-hub")).thenAnswer(invocation -> {
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isInstanceOfSatisfying(
                    ProvisioningAuthentication.class, scope -> assertThat(scope.organizationId()).isEqualTo("a-hub"));
            return Optional.of(organization("a-hub", OrganizationKind.HUB));
        });

        // when
        var actual = sut.belongsToAHub("alice-sub");

        // then
        assertThat(actual).isTrue();
    }

    private void givenMemberships(Map<String, OrganizationKind> kinds) {

        when(memberships.membershipsFor("alice-sub"))
                .thenReturn(kinds.keySet().stream().sorted().map(id -> new OrganizationMembership(id, id)).toList());
        kinds.forEach((id, kind) -> when(registry.organization(id)).thenReturn(Optional.of(organization(id, kind))));
    }

    private static Organization organization(String id, OrganizationKind kind) {

        return new Organization(id, id, kind, OrganizationLifecycleState.ACTIVE, true);
    }
}
