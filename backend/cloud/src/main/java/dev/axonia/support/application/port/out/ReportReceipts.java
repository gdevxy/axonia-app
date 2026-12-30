package dev.axonia.support.application.port.out;

import dev.axonia.support.application.ReportContext;
import dev.axonia.support.domain.Blocking;
import dev.axonia.support.domain.ReportCategory;
import dev.axonia.support.domain.ReportReference;

/**
 * Port: the record that a report was filed. Two methods rather than one because they run in two separate short
 * transactions either side of the outbound call, which is the point - no transaction is held open across it.
 */
public interface ReportReceipts {

    void recordPending(ReportReference reference, ReportContext context, ReportCategory category, Blocking blocking);

    /** Settles a pending receipt. Never throws for a missing row: the reporter's answer does not depend on it. */
    void settle(ReportReference reference, boolean accepted);
}
