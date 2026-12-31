package dev.axonia.keycloak.assertion;

import jakarta.ws.rs.core.Response;

import org.keycloak.Config;
import org.keycloak.broker.provider.AuthenticationRequest;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.broker.saml.SAMLIdentityProvider;
import org.keycloak.broker.saml.SAMLIdentityProviderConfig;
import org.keycloak.broker.saml.SAMLIdentityProviderFactory;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.saml.validators.DestinationValidator;

/** Keycloak's SAML provider, under its own id, storing what {@link ConnectionImport} settled for a connection. */
public class SamlProviderFactory extends SAMLIdentityProviderFactory {

    private DestinationValidator destinations;

    @Override
    public int order() {
        return 1;
    }

    @Override
    public void init(Config.Scope config) {

        super.init(config);
        destinations = DestinationValidator.forProtocolMap(config.getArray("knownProtocols"));
    }

    @Override
    public SAMLIdentityProvider create(KeycloakSession session, IdentityProviderModel model) {
        return new Provider(session, new SAMLIdentityProviderConfig(model), destinations);
    }

    private static final class Provider extends SAMLIdentityProvider {

        Provider(KeycloakSession session, SAMLIdentityProviderConfig config, DestinationValidator destinations) {
            super(session, config, destinations);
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
