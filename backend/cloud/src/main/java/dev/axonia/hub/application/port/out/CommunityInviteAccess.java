package dev.axonia.hub.application.port.out;

/**
 * Port: who may work with invite links in a hub's single community. Backed by the community context's canInviteMembers
 * management-policy axis: an organizer always may; a member may when the axis is open.
 */
public interface CommunityInviteAccess {

    boolean canInviteMembers(String hubSlug, String userId);

    boolean isOrganizer(String hubSlug, String userId);
}
