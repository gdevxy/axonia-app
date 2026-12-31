package dev.axonia.keycloak.assertion;

import java.util.Optional;

import jakarta.ws.rs.core.Response;

import org.keycloak.broker.provider.AuthenticationRequest;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.broker.provider.IdentityBrokerException;
import org.keycloak.services.ErrorPage;
import org.keycloak.services.messages.Messages;
import org.keycloak.services.resources.IdentityBrokerService;
import org.keycloak.sessions.AuthenticationSessionModel;

/** A provider is linked to an account by a first sign-in through it, never because somebody signed in asks for it. */
final class LinkingOnRequest {

    private LinkingOnRequest() {
    }

    /** What somebody asking is answered instead of being sent to the provider. */
    static Optional<Response> refusal(AuthenticationRequest request) {

        var signingIn = request.getAuthenticationSession();
        return isAsked(signingIn)
                ? Optional.of(ErrorPage.error(request.getSession(), signingIn, Response.Status.BAD_REQUEST,
                        Messages.INSUFFICIENT_PERMISSION))
                : Optional.empty();
    }

    static void refuse(BrokeredIdentityContext context) {

        if (isAsked(context.getAuthenticationSession())) {
            throw new IdentityBrokerException("A provider is linked by a first sign-in through it");
        }
    }

    private static boolean isAsked(AuthenticationSessionModel signingIn) {
        return signingIn != null && signingIn.getAuthNote(IdentityBrokerService.LINKING_IDENTITY_PROVIDER) != null;
    }
}
