package dev.axonia.keycloak.assertion;

import jakarta.ws.rs.core.Response;

import org.keycloak.broker.provider.AuthenticationRequest;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.representations.IDToken;
import org.keycloak.social.google.GoogleIdentityProvider;
import org.keycloak.social.google.GoogleIdentityProviderConfig;
import org.keycloak.social.google.GoogleIdentityProviderFactory;

/** Keycloak's Google provider, under its own id, keeping an address Google says it verified. */
public class GoogleProviderFactory extends GoogleIdentityProviderFactory {

    @Override
    public int order() {
        return 1;
    }

    @Override
    public GoogleIdentityProvider create(KeycloakSession session, IdentityProviderModel model) {
        return new Provider(session, new GoogleIdentityProviderConfig(model));
    }

    private static final class Provider extends GoogleIdentityProvider {

        Provider(KeycloakSession session, GoogleIdentityProviderConfig config) {
            super(session, config);
        }

        @Override
        public Response performLogin(AuthenticationRequest request) {
            return LinkingOnRequest.refusal(request).orElseGet(() -> super.performLogin(request));
        }

        @Override
        public void preprocessFederatedIdentity(KeycloakSession session, RealmModel realm,
                BrokeredIdentityContext context) {

            super.preprocessFederatedIdentity(session, realm, context);
            SocialArrival.begin(context);
            if (!Boolean.TRUE.equals(context.getContextData().get(IDToken.EMAIL_VERIFIED))) {
                context.setEmail(null);
                context.setUsername(context.getModelUsername());
            }
        }

        @Override
        public void updateBrokeredEmail(KeycloakSession session, RealmModel realm, UserModel user,
                BrokeredIdentityContext context) {

            super.updateBrokeredEmail(session, realm, user, context);
            SocialArrival.fillAddress(session, realm, user, context);
        }
    }
}
