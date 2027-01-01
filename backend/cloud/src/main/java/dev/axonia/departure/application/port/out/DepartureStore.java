package dev.axonia.departure.application.port.out;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.axonia.departure.domain.DepartureReason;

/** Who is out of which Organization. At most one departure per person and Organization. */
public interface DepartureStore {

    Optional<DepartureReason> reasonOf(String organizationId, String subject);

    /** Every Organization the person is out of. Must run under the person's own scope. */
    List<String> organizationsDepartedBy(String subject);

    Set<String> subjectsOutOf(String organizationId);

    Set<String> subjectsSwitchedOffIn(String organizationId);

    /** Whether the directory last said they are out, beside or instead of an Owner. False when nothing is recorded. */
    boolean isSwitchedOffByDirectory(String organizationId, String subject);

    /** Notes what the directory says about somebody an Owner removed, whose removal stands. */
    void noteDirectory(String organizationId, String subject, boolean switchedOff);

    /** Whoever the identity provider may still list as a member of this Organization. */
    List<String> pendingAtIdentityProvider(String organizationId);

    /** Never waits: a record somebody else is changing stays due, and telling twice is harmless. */
    void identityProviderTold(String organizationId, String subject);

    /**
     * For somebody whose account is gone: no departure of theirs is kept, except one a directory decided, which goes
     * when the directory's own record of them does. Never waits either, and what it leaves stays due.
     */
    void forget(String organizationId, String subject);

    /** Replaces whatever was recorded before, a return included, and leaves the identity provider to be told. */
    void record(String organizationId, String subject, DepartureReason reason);

    /** False when the person was not out. */
    boolean clear(String organizationId, String subject);
}
