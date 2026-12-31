package dev.axonia.keycloak.assertion;

import jakarta.ws.rs.core.Response;

import org.keycloak.broker.oidc.OIDCIdentityProvider;
import org.keycloak.broker.oidc.OIDCIdentityProviderConfig;
import org.keycloak.broker.oidc.OIDCIdentityProviderFactory;
import org.keycloak.broker.provider.AuthenticationRequest;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;

/** Keycloak's OIDC provider, under its own id, storing what {@link ConnectionImport} settled for a connection. */
public class OidcProviderFactory extends OIDCIdentityProviderFactory {

    @Override
    public int order() {
        return 1;
    }

    @Override
    public void postInit(KeycloakSessionFactory factory) {

        super.postInit(factory);
        factory.register(NewAccount::onEvent);
    }

    @Override
    public OIDCIdentityProvider create(KeycloakSession session, IdentityProviderModel model) {
        return new Provider(session, new OIDCIdentityProviderConfig(model));
    }

    private static final class Provider extends OIDCIdentityProvider {

        Provider(KeycloakSession session, OIDCIdentityProviderConfig config) {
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
            ConnectionImport.begin(session, realm, context);
        }

        @Override
        public void importNewUser(KeycloakSession session, RealmModel realm, UserModel user,
                BrokeredIdentityContext context) {

            super.importNewUser(session, realm, user, context);
            ConnectionImport.created(session, user, context);
        }

        @Override
        public void updateBrokeredEmail(KeycloakSession session, RealmModel realm, UserModel user,
                BrokeredIdentityContext context) {

            if (ConnectionImport.decidesTheAddress(context)) {
                ConnectionImport.updateAddress(session, realm, user, context);
            } else {
                super.updateBrokeredEmail(session, realm, user, context);
            }
        }

        @Override
        public void updateBrokeredUser(KeycloakSession session, RealmModel realm, UserModel user,
                BrokeredIdentityContext context) {

            super.updateBrokeredUser(session, realm, user, context);
            ConnectionImport.update(session, realm, user, context);
        }
    }
}
