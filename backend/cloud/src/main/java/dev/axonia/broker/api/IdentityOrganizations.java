package dev.axonia.broker.api;

import java.util.List;

/**
 * Outbound port for provisioning self-serve hub Organizations in the identity broker.
 *
 * <p>
 * Closed: only the Cloud's hubs provision identity-provider organizations. Deleting a person's account is
 * {@link dev.axonia.identity.api.spi.IdentityAccounts}, which open erasure asks in every edition.
 *
 * <p>
 * The primary adapter is Keycloak's Admin REST API (Organizations model). An implementation must be idempotent: every
 * operation tolerates being invoked repeatedly for the same hub.
 */
public interface IdentityOrganizations {

    /** Create-or-find the Keycloak Organization whose alias is the hub id; returns Keycloak's internal org id. */
    String ensureHubOrganization(String alias, String displayName);

    /**
     * Add a user (by JWT sub == Keycloak user id) to the Keycloak Organization. Idempotent: tolerates 409. Refuses with
     * {@code account_gone} when the identity provider no longer holds that user.
     */
    void addMember(String keycloakOrganizationId, String userSubject);

    /**
     * Removes a user from the hub's identity-provider organization, resolving the org by alias. Idempotent: an absent
     * organization or a user who is not a member are both success - the desired end state (no membership) already
     * holds. The person's account always survives, also when a company login created it.
     */
    void removeMember(String alias, String userSubject);

    /**
     * Whether the identity provider says that it holds no account of this person any more. Fails when it cannot say.
     */
    boolean isAccountGone(String userSubject);

    /**
     * Everybody the identity provider counts as a member, by subject; nobody when it holds no such organization. Fails
     * when they cannot all be read.
     */
    List<String> memberSubjects(String alias);

    /**
     * Passes on the hub's new name. Another hub may have the same one. The organization must already exist - a missing
     * alias is a broken invariant, not a create-on-demand case.
     */
    void renameHubOrganization(String alias, String displayName);

    /**
     * Creates the identity-provider organization for a brand-new hub. Unlike {@link #ensureHubOrganization}, a
     * pre-existing organization under this alias is a stale orphan from an earlier deletion whose identity-side cleanup
     * failed - it is replaced (deleted, then created fresh) so its old members can never ride into the new hub.
     *
     * @return the identity provider's organization id
     */
    String createFreshHubOrganization(String alias, String displayName);

    /**
     * Deletes a hub's identity-provider organization and, with it, all its memberships. Idempotent: an organization
     * that is already absent is success, not an error.
     */
    void deleteHubOrganization(String alias);
}
