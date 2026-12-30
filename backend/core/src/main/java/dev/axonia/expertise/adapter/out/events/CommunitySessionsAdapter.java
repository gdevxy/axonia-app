package dev.axonia.expertise.adapter.out.events;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import dev.axonia.events.api.TalkHistory;
import dev.axonia.expertise.application.port.out.CommunitySessions;
import dev.axonia.expertise.domain.CommunitySession;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class CommunitySessionsAdapter implements CommunitySessions {

    private final TalkHistory talkHistory;

    @Override
    public List<CommunitySession> of(String organizationId, long communityId, Instant now) {

        return talkHistory.sessionsOf(organizationId, communityId, now).stream()
                .map(session -> new CommunitySession(session.sessionId(), session.title(), session.scheduledAt(),
                        session.seriesTimeZone(), session.held(), session.over(), session.talks()))
                .toList();
    }
}
