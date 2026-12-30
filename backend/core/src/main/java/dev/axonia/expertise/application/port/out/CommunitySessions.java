package dev.axonia.expertise.application.port.out;

import java.time.Instant;
import java.util.List;

import dev.axonia.expertise.domain.CommunitySession;

public interface CommunitySessions {

    /** The community's held and scheduled sessions with the tags of their talks, earliest first. */
    List<CommunitySession> of(String organizationId, long communityId, Instant now);
}
