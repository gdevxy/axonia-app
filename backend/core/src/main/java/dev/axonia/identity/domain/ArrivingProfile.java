package dev.axonia.identity.domain;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * What a directory has already said about somebody who arrives for the first time: whether it switched them off, and
 * the one profile at their address that nobody has signed in as, if there is exactly one. Two profiles at an address,
 * or one that holds a subject, are never theirs to take.
 */
public record ArrivingProfile(boolean switchedOff, Optional<UserAccount> unclaimed) {

    public static final ArrivingProfile NONE = new ArrivingProfile(false, Optional.empty());

    /**
     * Somebody present at the address decides over anybody switched off there. Only a directory writes a profile
     * without a subject; one that holds a subject counts as switched off where a directory pushed it, so that somebody
     * who left bars nobody.
     */
    public static ArrivingProfile among(List<UserAccount> atOneAddress) {

        var present = atOneAddress.stream().filter(UserAccount::active).toList();
        if (!present.isEmpty()) {
            return new ArrivingProfile(false, onlyUnclaimed(present));
        }
        var switchedOff = atOneAddress.stream().filter(holdsNoSubject().or(profile -> profile.externalId() != null))
                .toList();
        return new ArrivingProfile(!switchedOff.isEmpty(), onlyUnclaimed(switchedOff));
    }

    public boolean isKnown() {

        return switchedOff || unclaimed.isPresent();
    }

    private static Optional<UserAccount> onlyUnclaimed(List<UserAccount> profiles) {

        return profiles.size() == 1 ? profiles.stream().filter(holdsNoSubject()).findFirst() : Optional.empty();
    }

    private static Predicate<UserAccount> holdsNoSubject() {

        return profile -> profile.userId() == null;
    }
}
