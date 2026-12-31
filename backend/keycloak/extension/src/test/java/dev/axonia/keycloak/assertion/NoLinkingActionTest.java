package dev.axonia.keycloak.assertion;

import org.junit.jupiter.api.Test;
import org.keycloak.authentication.InitiatedActionSupport;
import org.keycloak.authentication.RequiredActionContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class NoLinkingActionTest {

    private final NoLinkingAction action = new NoLinkingAction();
    private final RequiredActionContext context = mock(RequiredActionContext.class);

    @Test
    void itTakesThePlaceOfKeycloaksAction() {

        assertThat(action.getId()).isEqualTo("idp_link");
        assertThat(action.order()).isPositive();
        assertThat(action.initiatedActionSupport()).isEqualTo(InitiatedActionSupport.NOT_SUPPORTED);
    }

    @Test
    void askedForItIsPassedOver() {

        action.requiredActionChallenge(context);

        verify(context).ignore();
        verifyNoMoreInteractions(context);
    }

    @Test
    void answeredItEnds() {

        action.processAction(context);

        verify(context).cancel();
        verifyNoMoreInteractions(context);
    }
}
