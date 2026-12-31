package dev.axonia.privacy.api.spi;

/**
 * One person's data rights, for as long as one question to the product takes to answer. An implementation may read what
 * it needs from afar on first use and then keep it, so every answer of one instance rests on the same reading. It
 * throws when it cannot tell, because a guess would erase or withhold data wrongly.
 *
 * <p>
 * Every question that names an Organization is asked inside that Organization's scope and outside any transaction.
 */
public interface PersonRights {

    /** Everything is the Organization's: the answer where nobody contributes another. */
    PersonRights NONE = new PersonRights() {

        @Override
        public boolean ownsAccount() {

            return false;
        }

        @Override
        public boolean exercisedIn(String organizationId) {

            return false;
        }

        @Override
        public boolean membershipEndedIn(String organizationId) {

            return false;
        }

        @Override
        public boolean erasedAfterLeaving(String organizationId) {

            return false;
        }
    };

    /** Whether the account is the person's own, whichever Organizations they belong to. */
    boolean ownsAccount();

    /** Whether they, and not the Organization, export and erase what it holds about them as its member. */
    boolean exercisedIn(String organizationId);

    /** Whether their membership is over although the identity provider still lists it. */
    boolean membershipEndedIn(String organizationId);

    /** Whether erasing their account also erases what an Organization they no longer belong to holds about them. */
    boolean erasedAfterLeaving(String organizationId);
}
