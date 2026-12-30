package dev.axonia.hub.application;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

/** Both limits are optional: null expiresInDays means the link never expires, null maxUses means no use limit. */
public record CreateInviteRequest(@Positive @Max(365) Integer expiresInDays, @Positive Integer maxUses) {
}
