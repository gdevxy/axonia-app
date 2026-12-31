package dev.axonia.identity.api.pat;

/** Answers whether somebody has a profile in an Organization and is not out of it. */
public interface MemberAccounts {
    boolean isActive(String organizationId, String userId);
}
