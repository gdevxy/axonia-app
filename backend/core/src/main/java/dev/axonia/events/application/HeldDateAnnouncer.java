package dev.axonia.events.application;

import java.util.List;
import java.util.Objects;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import dev.axonia.events.api.SessionHeldDateChanged;
import dev.axonia.events.domain.SectionRecord;
import dev.axonia.events.domain.SessionRecord;
import dev.axonia.events.domain.SlotRecord;
import lombok.RequiredArgsConstructor;

/** Tells other contexts when a session's held date appears or moves. A session not held has no such date. */
@Component
@RequiredArgsConstructor
public class HeldDateAnnouncer {

    private final ApplicationEventPublisher eventPublisher;

    public void announce(SessionRecord before, SessionRecord after) {

        if (!after.isHeld() || before.isHeld() && before.getScheduledAt().equals(after.getScheduledAt())) {
            return;
        }
        eventPublisher.publishEvent(new SessionHeldDateChanged(after.getId(), after.getCommunityId(),
                after.getScheduledAt(), slotIds(after)));
    }

    private static List<Long> slotIds(SessionRecord session) {

        return Objects.requireNonNullElse(session.getSections(), List.<SectionRecord>of()).stream()
                .flatMap(section -> SessionSections.nonNullSlots(section.getSlots()).stream()).map(SlotRecord::getId)
                .toList();
    }
}
