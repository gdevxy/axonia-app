package dev.axonia.departure.application;

import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.domain.DepartureReason;
import dev.axonia.identity.api.MemberActivation;
import dev.axonia.identity.api.UserDirectory.MemberStatus;
import dev.axonia.shared.api.error.ConflictException;
import lombok.RequiredArgsConstructor;

/** Why somebody is out right now, also where nothing but their profile says so. */
@Component
@RequiredArgsConstructor
class CurrentDepartures {

    private final DepartureStore departures;
    private final MemberProfile profile;
    private final MemberActivation activation;

    Optional<DepartureReason> reasonOf(String organizationId, String subject) {

        return departures.reasonOf(organizationId, subject)
                .or(() -> reasonOfAProfileThatIsOff(organizationId, subject));
    }

    /**
     * Whether what becomes of this person is the directory's to say, which it is only while it can still write here.
     */
    boolean areUpToTheDirectory(String organizationId, String subject) {

        return activation.isDirectoryConnected(organizationId)
                && (activation.isDirectoryManaged(organizationId, subject) || isSwitchedOff(organizationId, subject));
    }

    /** Nobody takes their own way back in from what a directory decided. */
    void requireNotSwitchedOff(String organizationId, String subject) {

        if (isSwitchedOff(organizationId, subject)) {
            throw new ConflictException("managed_by_directory",
                    "Directory sync switched this person off. Switching them on happens in the directory.");
        }
    }

    /** An Owner decides instead once the directory can no longer write here. */
    void requireOwnerMayLetBackIn(String organizationId, String subject) {

        if (activation.isDirectoryConnected(organizationId)) {
            requireNotSwitchedOff(organizationId, subject);
        }
    }

    /** What is recorded says so where anything is, because every departure leaves the profile off. */
    private boolean isSwitchedOff(String organizationId, String subject) {

        return departures.reasonOf(organizationId, subject).isPresent()
                ? departures.isSwitchedOffByDirectory(organizationId, subject)
                : activation.isDeactivatedByDirectory(organizationId, subject);
    }

    private Optional<DepartureReason> reasonOfAProfileThatIsOff(String organizationId, String subject) {

        return profile.of(organizationId, subject).filter(user -> user.status() == MemberStatus.DEACTIVATED)
                .map(_ -> activation.isDirectoryManaged(organizationId, subject)
                        ? DepartureReason.DIRECTORY
                        : DepartureReason.LEFT);
    }
}
