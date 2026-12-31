package dev.axonia.keycloak.assertion;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.OrganizationModel;
import org.keycloak.models.OrganizationModel.OrganizationMemberJoinEvent;
import org.keycloak.models.OrganizationModel.OrganizationMemberLeaveEvent;
import org.keycloak.models.UserModel;
import org.keycloak.organization.OrganizationProvider;
import org.keycloak.provider.ProviderEventListener;
import org.mockito.ArgumentCaptor;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NewAccountTest {

    private final UserModel account = mock(UserModel.class);
    private final KeycloakSession session = Arrivals.northwind();
    private final OrganizationProvider organizations = session.getProvider(OrganizationProvider.class);

    @Test
    void oneInNoOrganizationIsStamped() {

        when(organizations.getByMember(account)).thenAnswer(call -> Stream.empty());

        NewAccount.stamp(session, account);

        verify(account).setSingleAttribute(NewAccount.ATTRIBUTE, "true");
    }

    @Test
    void oneThatJoinedWithItsFirstSignInIsNot() {

        when(organizations.getByMember(account)).thenAnswer(call -> Stream.of(mock(OrganizationModel.class)));

        NewAccount.stamp(session, account);

        verify(account, never()).setSingleAttribute(NewAccount.ATTRIBUTE, "true");
    }

    @Test
    void joiningAnOrganizationTakesTheStampAway() {

        var joined = mock(OrganizationMemberJoinEvent.class);
        when(joined.getUser()).thenReturn(account);

        whatKeycloakTells().onEvent(joined);

        verify(account).removeAttribute(NewAccount.ATTRIBUTE);
    }

    /** Keycloak tells of a leave after it has removed a managed member's account. */
    @Test
    void leavingOneWritesNothingAndGivesNoStampBack() {

        var left = mock(OrganizationMemberLeaveEvent.class);
        when(left.getUser()).thenReturn(account);

        whatKeycloakTells().onEvent(left);

        verifyNoInteractions(account);
    }

    private static ProviderEventListener whatKeycloakTells() {

        var factory = mock(KeycloakSessionFactory.class);
        new OidcProviderFactory().postInit(factory);
        var listener = ArgumentCaptor.forClass(ProviderEventListener.class);
        verify(factory).register(listener.capture());
        return listener.getValue();
    }
}
