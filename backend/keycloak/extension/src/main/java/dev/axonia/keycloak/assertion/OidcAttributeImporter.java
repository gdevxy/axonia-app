package dev.axonia.keycloak.assertion;

import org.keycloak.broker.oidc.mappers.UserAttributeMapper;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.IdentityProviderMapperModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;

/** Keycloak's OIDC attribute importer, under its own id, with {@link ConnectionImport}'s rules for a connection. */
public class OidcAttributeImporter extends UserAttributeMapper {

    @Override
    public int order() {
        return 1;
    }

    @Override
    public void preprocessFederatedIdentity(KeycloakSession session, RealmModel realm,
            IdentityProviderMapperModel mapperModel, BrokeredIdentityContext context) {

        ConnectionImport.add(session, mapperModel.getConfig().get(USER_ATTRIBUTE), context,
                () -> super.preprocessFederatedIdentity(session, realm, mapperModel, context));
    }
}
