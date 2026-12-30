package dev.axonia.support.application;

import dev.axonia.support.domain.ReportCategory;

/** Where a report goes and the marker that lets the intake pipe trust it, as configured for this deployment. */
public interface ReportRouting {

    /** The intake address this category is routed to. */
    String addressFor(ReportCategory category);

    String fromAddress();

    String intakeMarker();
}
