package dev.axonia.keycloak.assertion;

import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.services.validation.Validation;

/** Somebody signing in through a provider of their own, on an address that provider verified. */
final class SocialArrival {

    private SocialArrival() {
    }

    /** A new account is named by the provider and its id for the person, which no other account is. */
    static void begin(BrokeredIdentityContext context) {

        LinkingOnRequest.refuse(context);
        context.setModelUsername(context.getIdpConfig().getAlias() + "." + context.getId());
    }

    /** An account that has no address takes the one its provider has verified since. */
    static void fillAddress(KeycloakSession session, RealmModel realm, UserModel user,
            BrokeredIdentityContext context) {

        var address = context.getEmail();
        if (address == null || !Validation.isBlank(user.getEmail())) {
            return;
        }
        if (session.users().getUserByEmail(realm, address) == null) {
            user.setEmail(address);
            user.setEmailVerified(Boolean.TRUE.equals(context.getIdpConfig().isTrustEmail()));
        } else {
            KeptApart.record(context);
        }
    }
}
