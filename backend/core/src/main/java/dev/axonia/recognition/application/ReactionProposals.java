package dev.axonia.recognition.application;

import java.util.function.Supplier;

import org.springframework.stereotype.Service;

import dev.axonia.media.api.ImageUpload;
import dev.axonia.recognition.application.port.out.CurrentUser;
import dev.axonia.recognition.application.port.out.OrganizationContext;
import dev.axonia.recognition.domain.ReactionDefinition;
import dev.axonia.recognition.domain.ReactionRateLimitedException;
import lombok.RequiredArgsConstructor;

/**
 * Proposes a custom reaction with its image. Every member may, so the rate limit is what bounds the uploads one person
 * can cause.
 */
@Service
@RequiredArgsConstructor
public class ReactionProposals {

    private final ReactionProposalRateLimiter rateLimiter;
    private final ReactionCatalogService catalog;
    private final ReactionImages images;
    private final OrganizationContext organizationContext;
    private final CurrentUser currentUser;

    public ReactionDefinition propose(String name, Supplier<ImageUpload> upload) {

        var attempt = rateLimiter.allow(currentUser.userId());
        if (!attempt.allowed()) {
            throw new ReactionRateLimitedException(attempt);
        }
        var imageKey = images.store(organizationContext.organizationId(), upload.get());
        try {
            return catalog.propose(name, imageKey);
        } catch (RuntimeException e) {
            images.deleteBlob(imageKey);
            throw e;
        }
    }
}
