package dev.axonia.identity.api;

/**
 * What a directory says about somebody who holds a subject: whether they are in. Published inside the writing
 * transaction when a write creates, deletes or states {@code active}, also where that changes nothing, and when the
 * first sign-in of somebody it had already switched off gives them their subject.
 */
public record DirectoryDecision(String organizationId, String userId, boolean active) {
}
