package dev.axonia.keycloak.linking;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.authenticators.broker.AbstractIdpAuthenticator;
import org.keycloak.authentication.authenticators.broker.util.SerializedBrokeredIdentityContext;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.FederatedIdentityModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;

/**
 * Links an arriving brokered identity to the local user already linked to the same upstream subject on a sibling alias
 * of the same axonia SSO connection.
 *
 * <p>
 * Roadmap 0035 provisions one identity provider per routable email domain. Keycloak records a brokered link per alias,
 * so a company that renames itself moves every member onto a second alias of their own connection, where nothing
 * recognises them: the default flow falls back to matching on the email address, and a rename changed that too. The
 * member is created as a second person, silently, and axonia keys eighteen tables on the subject that just changed.
 *
 * <p>
 * <strong>The linking key is the upstream subject, scoped to one connection.</strong> That is what makes automatic
 * linking safe here where {@code idp-auto-link} would not be. Only providers axonia provisioned for one connection
 * carry that connection's {@link SiblingAliases#CONNECTION_CONFIG_KEY} value, and every one of them points at the same
 * customer identity provider - so this can only ever join two arrivals the customer's own directory already asserts are
 * the same human. It never reads an email address, so a customer admin asserting somebody else's address on their own
 * identity provider still lands in the default account-linking path, unchanged.
 *
 * <p>
 * A miss is {@code attempted()}, never a failure: everything this does not recognise must behave exactly as it did
 * before this class existed.
 */
public class SiblingLinkAuthenticator extends AbstractIdpAuthenticator {

    @Override
    protected void authenticateImpl(AuthenticationFlowContext context, SerializedBrokeredIdentityContext serializedCtx,
            BrokeredIdentityContext brokerContext) {

        var subject = brokerContext.getId();
        if (subject == null || subject.isBlank()) {
            context.attempted();
            return;
        }
        var arrivingAlias = brokerContext.getIdpConfig().getAlias();
        var existing = findOnSiblingAlias(context, arrivingAlias, subject);
        if (existing == null) {
            context.attempted();
            return;
        }
        context.setUser(existing);
        context.success();
    }

    /**
     * The first sibling alias holding this subject, or null.
     *
     * <p>
     * Keycloak writes the federated identity for the arriving alias itself once the flow completes, so this
     * deliberately writes nothing: setting the user is the whole contribution.
     */
    private UserModel findOnSiblingAlias(AuthenticationFlowContext context, String arrivingAlias, String subject) {

        var realm = context.getRealm();
        for (var sibling : SiblingAliases.of(arrivingAlias, RealmConnections.byAlias(context.getSession()))) {
            var user = context.getSession().users().getUserByFederatedIdentity(realm,
                    new FederatedIdentityModel(sibling, subject, null));
            if (user != null) {
                return user;
            }
        }
        return null;
    }

    /**
     * Never reached: this authenticator renders no form, so Keycloak has no action to call back into. Implemented as a
     * fallthrough rather than left to throw, so an unexpected callback behaves like a miss instead of failing a
     * member's sign-in.
     */
    @Override
    protected void actionImpl(AuthenticationFlowContext context, SerializedBrokeredIdentityContext serializedCtx,
            BrokeredIdentityContext brokerContext) {

        context.attempted();
    }

    @Override
    public boolean requiresUser() {
        return false;
    }

    @Override
    public boolean configuredFor(KeycloakSession session, RealmModel realm, UserModel user) {
        return true;
    }

    @Override
    public void setRequiredActions(KeycloakSession session, RealmModel realm, UserModel user) {
        // Nothing to require: a member linked here has already proved who they are upstream.
    }

    @Override
    public void close() {
        // No resources held.
    }
}
