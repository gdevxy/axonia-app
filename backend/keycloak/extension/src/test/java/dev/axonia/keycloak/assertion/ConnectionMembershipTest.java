package dev.axonia.keycloak.assertion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.OrganizationIdentityProviderLinkModel;
import org.keycloak.models.OrganizationModel;
import org.keycloak.models.UserModel;
import org.keycloak.organization.OrganizationProvider;
import org.keycloak.representations.idm.MembershipType;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConnectionMembershipTest {

    private final KeycloakSession session = Arrivals.northwind();
    private final UserModel user = mock(UserModel.class);
    private final IdentityProviderModel provider = Arrivals.connection();
    private final OrganizationProvider organizations = session.getProvider(OrganizationProvider.class);
    private final OrganizationModel organization = organizations.getById(Arrivals.ORGANIZATION);

    @BeforeEach
    void anAccountWithAProvenAddress() {

        when(user.isEmailVerified()).thenReturn(true);
        when(user.getEmail()).thenReturn("ada@northwind.example");
        when(organization.isEnabled()).thenReturn(true);
        linked(true, MembershipType.MANAGED);
    }

    @Test
    void theMembershipIsOfTheKindTheConnectionGives() {

        ConnectionMembership.join(session, user, provider);
        verify(organizations).addManagedMember(organization, user);

        linked(true, MembershipType.UNMANAGED);
        ConnectionMembership.join(session, user, provider);
        verify(organizations).addMember(organization, user);
    }

    @Test
    void anUntrustedAddressJoinsNothing() {

        when(user.isEmailVerified()).thenReturn(false);

        assertNobodyJoins();
    }

    @Test
    void anAddressOutsideTheOrganizationJoinsNothing() {

        when(user.getEmail()).thenReturn("ada@elsewhere.example");

        assertNobodyJoins();
    }

    @Test
    void aSwitchedOffOrganizationIsNotJoined() {

        when(organization.isEnabled()).thenReturn(false);

        assertNobodyJoins();
    }

    @Test
    void aConnectionThatAddsNobodyAddsNobody() {

        linked(false, MembershipType.MANAGED);
        assertNobodyJoins();

        when(organizations.getIdentityProviderLink(organization, provider)).thenReturn(null);
        assertNobodyJoins();
    }

    @Test
    void aMemberIsNotAddedAgain() {

        when(organization.isMember(user)).thenReturn(true);

        assertNobodyJoins();
    }

    private void assertNobodyJoins() {

        ConnectionMembership.join(session, user, provider);
        verify(organizations, never()).addManagedMember(any(), any());
        verify(organizations, never()).addMember(any(), any());
    }

    private void linked(boolean autoMembership, MembershipType type) {

        var link = mock(OrganizationIdentityProviderLinkModel.class);
        when(link.isAutoMembership()).thenReturn(autoMembership);
        when(link.getMembershipType()).thenReturn(type);
        when(organizations.getIdentityProviderLink(organization, provider)).thenReturn(link);
    }
}
