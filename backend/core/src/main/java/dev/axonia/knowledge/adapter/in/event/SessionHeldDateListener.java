package dev.axonia.knowledge.adapter.in.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import dev.axonia.events.api.SessionHeldDateChanged;
import dev.axonia.knowledge.application.ArtifactEvidence;
import lombok.RequiredArgsConstructor;

/** Re-dates a session's artifacts inside the transaction that dated the session, so the two commit together. */
@Component
@RequiredArgsConstructor
class SessionHeldDateListener {

    private final ArtifactEvidence artifactEvidence;

    @EventListener
    void on(SessionHeldDateChanged event) {

        artifactEvidence.sessionDated(event.sessionId());
    }
}
