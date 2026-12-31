package dev.axonia.broker.api;

/**
 * Whose an account is, decided by the ways into it that exist today and not by the one used for this session or the one
 * the person first arrived through.
 *
 * <p>
 * Both answers are read live from the identity provider and may be slow. When it does not answer they throw, and a
 * caller must then neither erase nor record anything. Implementations enter each Organization's scope themselves, so
 * they must not be called from inside an open transaction.
 */
public interface AccountOwnership {

    /** Reads each way in on first use and at most once, so ask one instance for one decision and then drop it. */
    Account of(String subject);

    default boolean ownedByPerson(String subject) {

        return of(subject).ownedByPerson();
    }

    default boolean vouchedBy(String organizationId, String subject) {

        return of(subject).vouchedBy(organizationId);
    }

    /** One account, as one decision sees it. */
    interface Account {

        /**
         * Whether the person has a way in of their own: Google, GitHub or a password they set themselves. Somebody
         * still to set their first password has none yet.
         */
        boolean ownedByPerson();

        /**
         * Whether this company answers for the person too: they are linked to one of its sign-in connections, or its
         * directory manages them. It says nothing about whether they are still a member.
         */
        boolean vouchedBy(String organizationId);
    }
}
