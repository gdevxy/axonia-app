package dev.axonia.keycloak.assertion;

import org.keycloak.authentication.InitiatedActionSupport;
import org.keycloak.authentication.RequiredActionContext;
import org.keycloak.broker.provider.IdpLinkAction;

/** Keycloak's action for linking a provider on request, under its own id, which asks nothing and links nothing. */
public class NoLinkingAction extends IdpLinkAction {

    @Override
    public int order() {
        return 1;
    }

    @Override
    public InitiatedActionSupport initiatedActionSupport() {
        return InitiatedActionSupport.NOT_SUPPORTED;
    }

    @Override
    public void requiredActionChallenge(RequiredActionContext context) {
        context.ignore();
    }

    @Override
    public void processAction(RequiredActionContext context) {
        context.cancel();
    }
}
