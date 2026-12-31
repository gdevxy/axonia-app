package dev.axonia.broker.api;

import dev.axonia.identity.api.IdentityClaims;

/**
 * Port: every person who has signed in to axonia, whether or not they belong to any Organization (V109).
 *
 * <p>
 * {@code identity_user} cannot answer that question: it is keyed and isolated by Organization, so a person who signs in
 * and joins nothing has no row there and exists only in the identity provider. An account is a person on axonia rather
 * than on a tenant, isolated on {@code app.current_subject}, and implementations enter that person's
 * {@code SubjectScope} themselves. They therefore must not be called from inside an open transaction, where the scope
 * would be chosen too late to apply.
 */
public interface PlatformAccounts {

    /**
     * Records that the person these claims describe signed in now: the first sighting creates their account, and every
     * later one refreshes their email, display name and last-seen instant while keeping when axonia first saw them.
     */
    void recordSignIn(IdentityClaims claims);

    /**
     * Records a person axonia learned of other than by their signing in, unless they already have an account. An
     * existing account keeps its email, display name and last-seen instant; only its first-seen instant moves, and only
     * earlier, so a backfill that runs after the person's first sign-in still dates them from when they really arrived.
     * Safe to repeat. Returns whether an account was created.
     */
    boolean recordIfAbsent(PlatformAccount account);

    /**
     * Erases this person's account when everything they hold on axonia is inside enterprises: an active enterprise
     * membership and no active hub one. It does not ask whose the account is: a caller must already know from
     * {@link AccountOwnership} that the person has no way in of their own. Returns whether it was erased.
     */
    boolean eraseIfEnterpriseWorkforceOnly(String subject);
}
