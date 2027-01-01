package dev.axonia.hub.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.OwnedSpaces;
import dev.axonia.shared.api.error.ConflictException;

/** How many communities and companies one person may own when opening another. Nobody loses one they own already. */
@Component
public class OwnedSpacesLimit {

    private final OwnedSpaces ownedSpaces;
    private final int maxOwned;

    OwnedSpacesLimit(OwnedSpaces ownedSpaces, @Value("${axonia.spaces.max-owned:10}") int maxOwned) {

        this.ownedSpaces = ownedSpaces;
        this.maxOwned = maxOwned;
    }

    public void requireRoomFor(String subject) {

        if (ownedSpaces.countOf(subject) >= maxOwned) {
            throw new ConflictException("owned_spaces_limit",
                    "One person can own at most %d communities and companies.".formatted(maxOwned));
        }
    }

    /** The same, and it still holds when the caller's transaction commits. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireRoomUntilCommit(String subject) {

        ownedSpaces.hold(subject);
        requireRoomFor(subject);
    }
}
