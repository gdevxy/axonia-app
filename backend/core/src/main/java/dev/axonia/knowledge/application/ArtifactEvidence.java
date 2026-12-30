package dev.axonia.knowledge.application;

import java.time.Instant;
import java.util.HashSet;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.knowledge.api.ArtifactContributed;
import dev.axonia.knowledge.api.ArtifactRedated;
import dev.axonia.knowledge.application.port.out.ArtifactStore;
import dev.axonia.knowledge.application.port.out.AttachmentStore;
import dev.axonia.knowledge.application.port.out.OrganizationContext;
import dev.axonia.knowledge.application.port.out.SessionAccess;
import dev.axonia.knowledge.domain.StoredArtifact;
import lombok.RequiredArgsConstructor;

/**
 * Tells the expertise graph whose work an artifact is, and since when. A recording added years after the talk is dated
 * by the talk: the earliest held session the artifact is linked to counts when it precedes the artifact's own creation.
 */
@Component
@RequiredArgsConstructor
public class ArtifactEvidence {

    private final AttachmentStore attachmentStore;
    private final ArtifactStore artifactStore;
    private final SessionAccess sessionAccess;
    private final OrganizationContext organizationContext;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void contributed(StoredArtifact artifact) {

        eventPublisher.publishEvent(new ArtifactContributed(artifact.id(), artifact.communityId(),
                artifact.contributorUserId(), artifact.tags().stream().toList(), contributedAt(artifact)));
    }

    @Transactional
    public void linksChanged(StoredArtifact artifact) {

        eventPublisher
                .publishEvent(new ArtifactRedated(artifact.id(), artifact.communityId(), contributedAt(artifact)));
    }

    @Transactional
    public void sessionDated(Long sessionId) {

        artifactStore.linkedToSession(organizationContext.organizationId(), sessionId).forEach(this::linksChanged);
    }

    private Instant contributedAt(StoredArtifact artifact) {

        var sessionIds = new HashSet<>(attachmentStore.sessionIdsOf(artifact.organizationId(), artifact.id()));
        if (artifact.provenanceSessionId() != null) {
            sessionIds.add(artifact.provenanceSessionId());
        }
        return sessionAccess.earliestHeldAt(artifact.organizationId(), sessionIds)
                .filter(heldAt -> heldAt.isBefore(artifact.createdAt())).orElse(artifact.createdAt());
    }
}
