package dev.axonia.hub.application;

import java.util.List;

import dev.axonia.hub.domain.HubVisibility;

/** The community as it stands before it becomes a company, and everybody who would come along, newest first. */
public record ConversionPreview(String communityName, HubVisibility visibility, List<CommunityMember> members) {
}
