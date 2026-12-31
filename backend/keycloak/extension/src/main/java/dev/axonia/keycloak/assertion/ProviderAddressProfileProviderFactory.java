package dev.axonia.keycloak.assertion;

import org.keycloak.models.KeycloakSession;
import org.keycloak.userprofile.DeclarativeUserProfileProvider;
import org.keycloak.userprofile.DeclarativeUserProfileProviderFactory;

/** Takes the place of Keycloak's own user profile provider, whose id every realm's profile component names. */
public class ProviderAddressProfileProviderFactory extends DeclarativeUserProfileProviderFactory {

    @Override
    public int order() {
        return PROVIDER_PRIORITY + 1;
    }

    @Override
    public DeclarativeUserProfileProvider create(KeycloakSession session) {
        return new ProviderAddressProfileProvider(session, this);
    }
}
