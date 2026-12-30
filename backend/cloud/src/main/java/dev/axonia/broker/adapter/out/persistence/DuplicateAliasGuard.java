package dev.axonia.broker.adapter.out.persistence;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import dev.axonia.broker.application.port.out.AliasExclusivity;
import dev.axonia.broker.domain.SsoAliases;
import dev.axonia.shared.api.error.ConflictException;

/**
 * Refuses to write or remove a Keycloak alias that a second Organization's own row also claims.
 *
 * <p>
 * Keycloak identity provider aliases are realm-global, but {@code uq_sso_connection_alias} is unique per
 * {@code (organization_id, keycloak_idp_alias)} only. Rows created before {@link SsoAliases} began namespacing new
 * aliases by their Organization can therefore carry the same bare alias, such as {@code okta}, in two different
 * Organizations at once - both pointing at one realm-global identity provider.
 *
 * <p>
 * No per-caller ownership check can see that. The broker adapter's {@code ownedAliases} list is read back from the
 * caller's own rows, and in this state <em>both</em> Organizations really do own such a row, so both name the alias
 * honestly and each can still overwrite or delete the other's provider. The ambiguity is in the data, not in the
 * request, so the question has to be asked of the data: how many Organizations hold this alias at all.
 *
 * <p>
 * A connection holds an alias in two different places, and both have to be asked. {@code sso_connection} holds the base
 * alias it reserved at creation; {@code sso_connection_domain} holds one alias per domain it routes, none of which
 * appears in {@code sso_connection} at all. Asking only the first would leave every derived alias unguarded, and asking
 * only the second would leave a connection with no routable domain unguarded - which is exactly the connection whose
 * base alias the broker still writes.
 *
 * <p>
 * That question crosses Organizations, so it runs on the {@code tenantDiscoveryJdbcClient} pool for the reason
 * {@link dev.axonia.shared.configuration.TenantDiscoveryPool} documents: the primary pool is pinned to the caller's
 * {@code app.current_org} and RLS hides every other Organization's row from it, so the check issued there would answer
 * "sole holder" every time while every test stayed green. V79 and V86 grant this role the columns and the SELECT
 * policies the query needs, one migration per table.
 *
 * <p>
 * The refusal is containment, not repair. Resolving a duplicate means deleting one side's row directly in the database
 * and recreating the connection, then deleting that side's {@code federated_identity} links off the kept alias - which
 * signs its users out for good, and which is a security step rather than cleanup, because the kept alias is now solely
 * the other Organization's identity provider. That makes it an operator decision rather than an automated migration.
 * Nothing here fires for a legacy alias only one Organization holds, which is every legacy row but the duplicated ones:
 * those keep updating and deleting exactly as before.
 */
@Component
public class DuplicateAliasGuard implements AliasExclusivity {

    private final JdbcClient jdbc;

    DuplicateAliasGuard(@Qualifier("tenantDiscoveryJdbcClient") JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Passes when exactly one Organization holds {@code alias}, and throws otherwise.
     *
     * <p>
     * Every alias a caller passes is read back from a row it already holds - a {@code sso_connection} row
     * {@code requireOwned} returned, or one of that connection's own {@code sso_connection_domain} rows - so the
     * caller's own holder always exists in one of the two tables the count spans. That is what makes a count of zero
     * meaningful: it cannot mean "nobody holds this alias", it can only mean this query saw nothing at all - a missing
     * grant, a missing or non-matching SELECT policy, a pool re-pointed at the RLS-scoped datasource. Reading that as
     * "sole holder" would wave through exactly the write this class exists to refuse, and would do it silently, so a
     * blind guard refuses too. A thrown query already fails closed; this closes the case where the query succeeds and
     * returns nothing.
     *
     * <p>
     * An alias that is about to be derived for the first time is therefore never passed here: it holds no row yet, and
     * asking about it would read as blind and refuse a legitimate write. What protects that alias instead is the broker
     * adapter's per-alias ownership check, which refuses to write over a provider the caller has not named as its own.
     *
     * <p>
     * The message names the alias but never the other holder: which Organizations exist is not the caller's to learn,
     * and the operator running the audit query already has both sides.
     */
    @Override
    public void requireSoleHolder(String alias) {

        var holders = countHoldersOf(alias);
        if (holders == 0) {
            throw new ConflictException("SSO_ALIAS_UNVERIFIABLE", "Whether identity provider alias '" + alias
                    + "' is held by more than one Organization cannot be established right now, so this connection "
                    + "cannot be edited or deleted. The check reads across Organizations and is returning nothing at "
                    + "all, which is a deployment fault rather than a property of this connection.");
        }
        if (holders > 1) {
            throw new ConflictException("SSO_ALIAS_SHARED", "Identity provider alias '" + alias
                    + "' is claimed by more than one Organization, so changing or removing this connection would "
                    + "change another Organization's single sign-on. An operator has to resolve the duplicate before "
                    + "this connection can be edited or deleted.");
        }
    }

    /**
     * How many distinct Organizations hold {@code alias}, as a base alias or as a route. Reads only the columns V79 and
     * V86 grant, so counting rather than testing existence owes no grant change.
     */
    private long countHoldersOf(String alias) {

        return jdbc.sql("""
                SELECT count(DISTINCT holders.organization_id)
                FROM (
                    SELECT organization_id FROM sso_connection WHERE keycloak_idp_alias = :alias
                    UNION ALL
                    SELECT organization_id FROM sso_connection_domain WHERE keycloak_idp_alias = :alias
                ) holders
                """).param("alias", alias).query(Long.class).single();
    }
}
