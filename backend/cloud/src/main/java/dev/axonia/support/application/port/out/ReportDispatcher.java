package dev.axonia.support.application.port.out;

import dev.axonia.support.application.ReportMail;

/**
 * Port: hand a composed mail to whatever actually sends it. The domain knows a report is dispatched, not that a
 * particular vendor's HTTP API exists.
 */
public interface ReportDispatcher {

    /**
     * @throws dev.axonia.support.application.ReportUndeliverableException
     *             when the transport did not accept it.
     */
    void dispatch(ReportMail mail);
}
