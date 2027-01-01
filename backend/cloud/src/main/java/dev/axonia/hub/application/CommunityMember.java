package dev.axonia.hub.application;

import java.time.Instant;

import lombok.Builder;

/** Somebody who belongs to a community that may become a company. {@code owner} says whether they own it. */
@Builder
public record CommunityMember(String userId, String displayName, String avatarUrl, Instant joinedAt, boolean owner) {
}
