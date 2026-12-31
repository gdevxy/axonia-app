package dev.axonia.keycloak.assertion;

import java.util.ArrayList;
import java.util.Map;
import java.util.stream.Stream;

import org.keycloak.Config;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.UserModel;
import org.keycloak.userprofile.AttributeMetadata;
import org.keycloak.userprofile.Attributes;
import org.keycloak.userprofile.DeclarativeUserProfileProvider;
import org.keycloak.userprofile.DeclarativeUserProfileProviderFactory;
import org.keycloak.userprofile.UserProfileContext;
import org.keycloak.userprofile.UserProfileMetadata;

/**
 * Keycloak's user profile, where a person never types an address: it comes from a provider or from an administrator.
 * The username is held to the same, because Keycloak recognises an account by one that is an address. The realm of the
 * administrators keeps Keycloak's behaviour.
 */
class ProviderAddressProfileProvider extends DeclarativeUserProfileProvider {

    private final KeycloakSession session;

    ProviderAddressProfileProvider(KeycloakSession session, DeclarativeUserProfileProviderFactory factory) {

        super(session, factory);
        this.session = session;
    }

    @Override
    protected Attributes createAttributes(UserProfileContext context, Map<String, ?> attributes, UserModel user,
            UserProfileMetadata metadata) {

        if (!Config.getAdminRealm().equals(session.getContext().getRealm().getName())) {
            switch (context) {
                case IDP_REVIEW -> named(metadata).forEach(ProviderAddressProfileProvider::settled);
                case UPDATE_PROFILE, UPDATE_EMAIL, ACCOUNT ->
                    named(metadata).forEach(ProviderAddressProfileProvider::readOnly);
                default -> {
                    // An administrator, or somebody registering, decides for themselves.
                }
            }
        }
        return super.createAttributes(context, attributes, user, metadata);
    }

    private static Stream<AttributeMetadata> named(UserProfileMetadata metadata) {

        return Stream.of(UserModel.EMAIL, UserModel.USERNAME).flatMap(name -> metadata.getAttribute(name).stream());
    }

    private static void settled(AttributeMetadata attribute) {

        readOnly(attribute);
        attribute.addReadCondition(AttributeMetadata.ALWAYS_FALSE).setValidators(new ArrayList<>());
    }

    private static void readOnly(AttributeMetadata attribute) {
        attribute.addWriteCondition(AttributeMetadata.ALWAYS_FALSE).setRequired(AttributeMetadata.ALWAYS_FALSE);
    }
}
