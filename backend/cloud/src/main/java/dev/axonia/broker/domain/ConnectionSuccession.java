package dev.axonia.broker.domain;

import java.time.Instant;
import java.util.Map;

import lombok.Builder;

/**
 * The window a customer opened on one connection, as the console shows it.
 *
 * <p>
 * {@code open} is derived rather than asked for, because there are two ways a window is shut and a console that only
 * read {@code closedAt} would go on calling a lapsed one open. It is a stored component rather than a method so that
 * one clock decides it: the service's, the same one that stamps {@code closedAt}.
 *
 * <p>
 * A closed succession loses its predecessor and its rewrites, because closing nulls the row's own
 * {@code succeeds_connection_id}: the declaration does not outlive the decision to end it. What survives is what
 * happened - {@code closedAt}, {@code matchedCount}, and the end the window was given, which a close does not destroy
 * because a re-provisioning that a close could not reach goes on matching until exactly that instant.
 *
 * <p>
 * {@code matchedCount} outlives the rows it counts. Once {@code SuccessionRetentionUnit} has deleted them the number is
 * read off the connection instead, and {@code matchesPurged} is what tells the console the list behind it is gone
 * rather than empty.
 *
 * @param predecessorConnectionId
 *            the connection this one succeeds, null once the window is closed
 * @param predecessorDisplayName
 *            what that connection is called, null when it is gone or the window is closed
 * @param closesAt
 *            when the window lapses on its own, and once it is closed, when it would have
 * @param closedAt
 *            when an administrator ended it early
 * @param open
 *            whether address matching is running right now: not ended, and not lapsed
 * @param rewrites
 *            this connection's routable domains that changed, each mapped to the predecessor domain its addresses came
 *            from. A domain absent from the map kept its addresses
 * @param matchedCount
 *            how many members the succession has recognised so far
 * @param matchesPurged
 *            whether who they were is gone. The rows naming them are personal data and are deleted once matching has
 *            been over for the retention period, leaving {@code matchedCount} standing as the record of what happened
 */
@Builder
public record ConnectionSuccession(Long predecessorConnectionId, String predecessorDisplayName, Instant closesAt,
        Instant closedAt, boolean open, Map<String, String> rewrites, long matchedCount, boolean matchesPurged) {

    public ConnectionSuccession {
        rewrites = rewrites == null ? Map.of() : Map.copyOf(rewrites);
    }
}
