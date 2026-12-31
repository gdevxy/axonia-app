package dev.axonia.departure.adapter.in.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import dev.axonia.departure.application.DirectoryDepartures;
import dev.axonia.identity.api.DirectoryDecision;
import lombok.RequiredArgsConstructor;

/** Joins the directory's own transaction, so that a profile and the departure beside it change together. */
@Component
@RequiredArgsConstructor
class DirectoryDecisionListener {

    private final DirectoryDepartures departures;

    @EventListener
    void on(DirectoryDecision decision) {

        if (decision.active()) {
            departures.switchedOn(decision.organizationId(), decision.userId());
        } else {
            departures.switchedOff(decision.organizationId(), decision.userId());
        }
    }
}
