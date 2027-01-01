package dev.axonia.identity.api;

/**
 * An Organization the caller's identity can switch into, as rendered by an Org switcher. {@code badgeUrl} and
 * {@code accentColor} are null for a row the caller's <em>ambient</em> RLS scope cannot currently see, which falls back
 * to initials. {@code kind} is the raw {@code dev.axonia.organization.api.OrganizationKind} enum name ({@code "HUB"} or
 * {@code "ENTERPRISE"}) so the UI can group the list into Communities vs. Organizations.
 */
public record OrganizationMembershipView(String id, String name, String badgeUrl, String accentColor, String kind) {
}
