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
class WorkforceMembershipsTest {

    @Mock
    private OrganizationMembershipSource memberships;

    @Mock
    private OrganizationRegistry registry;

    private final List<String> pastMemberships = new ArrayList<>();

    private WorkforceMemberships sut;

    @BeforeEach
    void setUp() {

        sut = new WorkforceMemberships(memberships, registry, List.of(subject -> pastMemberships));
    }

    @Test
    void isEnterpriseWorkforceOnly_whenEveryMembershipIsAnEnterprises() {

        // given
        givenMemberships(Map.of("acme", OrganizationKind.ENTERPRISE, "globex", OrganizationKind.ENTERPRISE));

        // when
        var actual = sut.isEnterpriseWorkforceOnly("alice-sub");

        // then
        assertThat(actual).isTrue();
    }

    @Test
    void isNotEnterpriseWorkforceOnly_whenAnyMembershipIsAHubs() {

        // given
        givenMemberships(Map.of("acme", OrganizationKind.ENTERPRISE, "a-hub", OrganizationKind.HUB));

        // when
        var actual = sut.isEnterpriseWorkforceOnly("alice-sub");

        // then
        assertThat(actual).isFalse();
    }

    @Test
    void isNotEnterpriseWorkforceOnly_whenThereIsNoMembership() {

        // given
        givenMemberships(Map.of());

        // when
        var actual = sut.isEnterpriseWorkforceOnly("alice-sub");

        // then
        assertThat(actual).isFalse();
    }

    /** The identity provider may list a company somebody is out of until it has heard of it. */
    @Test
    void isNotEnterpriseWorkforceOnly_whenTheOnlyEnterpriseIsStillListedThoughLeft() {

        // given
        when(memberships.membershipsFor("alice-sub")).thenReturn(List.of(new OrganizationMembership("acme", "Acme")));
        pastMemberships.add("acme");

        // when
        var actual = sut.isEnterpriseWorkforceOnly("alice-sub");

        // then
        assertThat(actual).isFalse();
    }

    /** A membership whose Organization the registry does not hold is neither kind. */
    @Test
    void isNotEnterpriseWorkforceOnly_whenNoMembershipsKindIsKnown() {

        // given
        when(memberships.membershipsFor("alice-sub")).thenReturn(List.of(new OrganizationMembership("gone", "Gone")));
        when(registry.organization("gone")).thenReturn(Optional.empty());

        // when
        var actual = sut.isEnterpriseWorkforceOnly("alice-sub");

        // then
        assertThat(actual).isFalse();
    }

    /** The sign-in names no Organization, so each kind is read inside the scope of the one it belongs to. */
    @Test
    void readsEachMembershipsKindInsideThatOrganizationsOwnScope() {

        // given
        when(memberships.membershipsFor("alice-sub")).thenReturn(List.of(new OrganizationMembership("acme", "Acme")));
        when(registry.organization("acme")).thenAnswer(invocation -> {
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isInstanceOfSatisfying(
                    ProvisioningAuthentication.class, scope -> assertThat(scope.organizationId()).isEqualTo("acme"));
            return Optional.of(organization("acme", OrganizationKind.ENTERPRISE));
        });

        // when
        var actual = sut.isEnterpriseWorkforceOnly("alice-sub");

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
