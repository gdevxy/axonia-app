package dev.axonia.keycloak.linking;

import java.time.Instant;
import java.util.Map;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.authenticators.broker.AbstractIdpAuthenticator;
import org.keycloak.authentication.authenticators.broker.util.SerializedBrokeredIdentityContext;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.ModelValidationException;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.organization.OrganizationProvider;

/**
 * Links an arriving brokered identity to the member who used to arrive through the connection this one succeeds.
 *
 * <p>
 * Roadmap 0073. A customer replaces their identity provider and rewrites every address at the same time. The new
 * provider issues subjects nothing has ever seen, so {@link SiblingLinkAuthenticator} finds nothing, and the default
 * chain falls back to matching on the address - which the rename changed too. The member is created as a second person
 * in silence, and axonia keys thirty-six columns across thirty-three tables on the subject that just changed.
 *
 * <p>
 * <strong>Why matching on an address is safe here and nowhere else.</strong> It is not the address that makes this
 * safe; it is {@link #holdsAPredecessorLink}. The candidate must already hold a federated identity on an alias of the
 * <em>predecessor connection</em>, so the set of accounts a succession can reach is exactly the set that connection
 * already authenticated. An administrator opening one gains no reach over anybody they did not already control:
 * socially signed-up members, members invited at a domain the Organization does not route, and members of other
 * Organizations are all outside it. Take that clause away and this becomes {@code idp-auto-link}, which is an account
 * takeover.
 *
 * <p>
 * <strong>Why this is a second class and not a branch inside {@link SiblingLinkAuthenticator}.</strong> That one never
 * reads an address and never leaves one connection, and its javadoc warns it is "one well-meant patch away from falling
 * back on an address when the subject lookup misses". This is that patch, and it must live somewhere a reader can see
 * it is a different rule with a different justification and a customer's declaration behind it.
 *
 * <p>
 * A miss is {@code attempted()}, never a failure: everything this does not recognise behaves exactly as it did before
 * this class existed.
 */
public class SuccessionLinkAuthenticator extends AbstractIdpAuthenticator {

    @Override
    protected void authenticateImpl(AuthenticationFlowContext context, SerializedBrokeredIdentityContext serializedCtx,
            BrokeredIdentityContext brokerContext) {

        var arriving = brokerContext.getIdpConfig();
        var config = arriving.getConfig();
        var lookFor = SuccessionMatch.addressToLookFor(brokerContext.getEmail(), config,
                domain -> routesTo(context.getSession(), domain, arriving.getAlias()), Instant.now());
        if (lookFor.isEmpty() || context.getRealm().isDuplicateEmailsAllowed()) {
            context.attempted();
            return;
        }
        var existing = candidate(context, lookFor.get());
        if (existing == null || !holdsAPredecessorLink(context, existing, config)
                || alreadyLinkedHere(context, existing, arriving.getAlias())) {
            context.attempted();
            return;
        }
        context.setUser(existing);
        context.success();
    }

    /**
     * Whether the Organization owning {@code domain} routes it to {@code alias}.
     *
     * <p>
     * Read from Keycloak's own Organization model, never from a key the backend writes. Since Keycloak 26.8 a domain's
     * route is a column of the domain, which the upgrade's migration filled from the {@code kc.org.domain} key it then
     * deleted; a backend-written copy would be missing on every provider nobody has saved since, and the rewrite would
     * quietly apply to nobody.
     *
     * <p>
     * Routed means bound to the alias and redirecting there, the same two facts the backend's verification asserts. A
     * domain Keycloak refuses to look up is not routed here: an upstream controls the address it asserts, and an
     * unjudgeable one is never rewritten.
     */
    private static boolean routesTo(KeycloakSession session, String domain, String alias) {

        var organizations = session.getProvider(OrganizationProvider.class);
        if (organizations == null) {
            return false;
        }
        try {
            var organization = organizations.getByDomainName(domain);
            return organization != null
                    && organization.getDomains().anyMatch(held -> domain.equalsIgnoreCase(held.getName())
                            && alias.equals(held.getIdentityProviderAlias()) && held.isAutoRedirect());
        } catch (ModelValidationException e) {
            return false;
        }
    }

    /**
     * The one realm user holding this address, or null.
     *
     * <p>
     * One or none only because the realm forbids duplicate addresses, which is why a realm that allows them is refused
     * above before the address is ever read: Keycloak answers this lookup with a {@code ModelDuplicateException} rather
     * than a user in that case, which would turn a miss into a failed sign-in. Keycloak's own
     * {@code IdpCreateUserIfUniqueAuthenticator} guards the same call the same way.
     */
    private static UserModel candidate(AuthenticationFlowContext context, String address) {

        return context.getSession().users().getUserByEmail(context.getRealm(), address);
    }

    /**
     * Whether this member already arrived through the predecessor connection. The clause the safety of the whole
     * feature rests on: see the class javadoc.
     */
    private static boolean holdsAPredecessorLink(AuthenticationFlowContext context, UserModel user,
            Map<String, String> arrivingConfig) {

        var realm = context.getRealm();
        var session = context.getSession();
        for (var alias : SuccessionMatch.predecessorAliases(SuccessionMatch.predecessorOf(arrivingConfig),
                RealmConnections.byAlias(session))) {
            if (session.users().getFederatedIdentity(realm, user, alias) != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether somebody else's arrival already claimed this alias on this account. Keycloak holds one link per user per
     * provider, so a second one here would mean two upstream people on one account - refused rather than resolved.
     */
    private static boolean alreadyLinkedHere(AuthenticationFlowContext context, UserModel user, String arrivingAlias) {

        return context.getSession().users().getFederatedIdentity(context.getRealm(), user, arrivingAlias) != null;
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
