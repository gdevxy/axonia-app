package dev.axonia.broker.domain;

import java.util.Locale;
import java.util.Map;

/**
 * Why a brokered sign-in test did not pass, as a bounded reason code.
 *
 * <p>
 * An enum rather than a message, because {@code sso_connection.last_test_detail} is declared non-personal under
 * ADR-0017 and that declaration is a constraint on what may be written there as much as a description of what is. The
 * hazard is concrete: the natural implementation is "store the error the sign-in came back with", and this feature's
 * headline error is <em>"You are already authenticated as different user 'alice' in this session"</em> - a username,
 * quoted verbatim. {@code PersonalDataFootprintTest} reads {@code information_schema}, so it can see that the column
 * exists and never what a customer's row put in it; the type is therefore the guard. See
 * {@code BrokerPersonalDataFootprint.ssoConnection}.
 *
 * <p>
 * What the browser reports arrives at {@link #reportedAs} as free text and never leaves it as free text: a code this
 * enum knows becomes that code, and everything else becomes {@link #PROVIDER_ERROR}. Mapping rather than capping,
 * because a cap still stores whatever the identity provider chose to say, and an identity provider says usernames.
 */
public enum ConnectionTestFailure {

    /** The test came back with no token and said nothing about why. */
    NO_TOKEN,

    /** A token came back, and the realm's own signing keys do not vouch for it. */
    TOKEN_NOT_VERIFIED,

    /**
     * The token is genuine and the sign-in it records did not go through the connection under test - either through
     * another one, or through no identity provider at all. The second case is the one that makes this check
     * load-bearing: measured against Keycloak 26.7.3 on 2026-09-05, a browser that already holds a realm session is
     * answered by the {@code Cookie} authenticator before {@code Identity Provider Redirector} ever runs, the
     * {@code kc_idp_hint} is ignored, and the administrator is handed a validly signed token for themselves having
     * never contacted the provider. It verifies perfectly and carries no {@code identity_provider} claim.
     *
     * <p>
     * It also covers a token whose {@code org} claim names another Organization: a bare alias is realm-global and
     * legacy rows can hold the same one twice over, so a sign-in through somebody else's provider of that name would
     * otherwise resolve inside this Organization and report a connection nobody used as working.
     */
    NOT_THIS_CONNECTION,

    /**
     * The token is genuine and the sign-in went through the connection under test, but through another of its aliases
     * than the one the ticket was minted for. Every routed domain is served by an identity provider of its own, and
     * every provider consumes assertions at its own endpoint, so a sign-in through the base alias proves nothing about
     * a second domain's reply URL, and the other way round. Measured 2026-09-09: the second domain of a connection
     * whose row read "Routing sign-in" was refused by Entra with AADSTS50011, because only the first alias's reply URL
     * had ever been registered. Reachable when the person ran the test with an address the identity provider routed
     * through a sibling alias, or when the browser already held a session on one.
     */
    NOT_THIS_ROUTE,

    /**
     * The sign-in arrived through the connection under test and proved nothing, on a connection that names a Microsoft
     * directory and whose sign-ins are supposed to prove it. The token carried no {@code entra_tid}, or one naming a
     * different directory from the one the connection claims, so {@code tenantProvedAt} is still null - which means
     * Graph stays off and no email domain can be vouched for. The usual cause is the {@code entra-tid-importer} broker
     * mapper being absent from the identity provider: axonia reconciles it onto every Entra connection at each save, so
     * a connection last saved before the importer existed for its protocol has never carried it. Over SAML this code is
     * reachable only on a connection resting on Microsoft's downloaded keys; one on a pasted certificate expects no
     * proof and passes. Recording this as a pass would show green beside a feature that silently does not work.
     *
     * <p>
     * A connection that names no directory at all reports {@link #NO_TENANT_NAMED} instead, so this code always means
     * the identity-provider side of the proof, the mapper on the connection, which the console does not show.
     */
    TENANT_NOT_PROVED,

    /**
     * The connection is one whose sign-ins are supposed to prove a directory (see
     * {@code EntraTenantProof.expectsATenantProof}) and its Microsoft directory id is empty, so a sign-in through it
     * has nothing to be measured against and can never prove anything. Every such test fails until the connection is
     * given the tenant it federates, and the repair is a field on the connection itself rather than anything in the
     * realm: the V9 backfill can leave a row with {@code provider} ENTRA and no tenant, and editing that row is how its
     * owner puts the tenant back. Graph stays off and no email domain can be vouched for meanwhile, exactly as
     * {@link #TENANT_NOT_PROVED}, which is why this is a failed test and not a pass.
     */
    NO_TENANT_NAMED,

    /** Keycloak refused to start a second session in a browser that already holds one. */
    SESSION_ALREADY_HELD,

    /** Somebody declined the sign-in at the provider. */
    ACCESS_DENIED,

    /** The provider refused for a reason this enum does not name. */
    PROVIDER_ERROR;

    private static final Map<String, ConnectionTestFailure> REPORTED = Map.of("different_user_authenticated",
            SESSION_ALREADY_HELD, "access_denied", ACCESS_DENIED);

    /**
     * The reason code for what the browser reported, which is an OAuth error code when it is anything this enum knows
     * and arbitrary text otherwise. Never returns a value derived from the text itself.
     */
    public static ConnectionTestFailure reportedAs(String providerErrorCode) {

        if (providerErrorCode == null || providerErrorCode.isBlank()) {
            return NO_TOKEN;
        }
        return REPORTED.getOrDefault(providerErrorCode.strip().toLowerCase(Locale.ROOT), PROVIDER_ERROR);
    }

    public static String nameOf(ConnectionTestFailure failure) {

        return failure == null ? null : failure.name();
    }
}
