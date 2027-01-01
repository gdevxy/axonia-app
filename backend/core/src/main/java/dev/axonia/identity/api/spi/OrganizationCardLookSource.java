package dev.axonia.identity.api.spi;

import java.util.Collection;
import java.util.Map;

/**
 * Read-only port over the Organization registry, keyed by organization id. Declared here so the identity module keeps
 * zero module dependencies (enumeration stays with the identity provider); the hub module implements it.
 *
 * <p>
 * The two reads are deliberately gated differently. Look (badge, accent colour) is sensitive presentation data: it
 * stays behind the caller's <strong>ambient</strong> RLS scope, so a row the caller cannot currently see is simply
 * absent and the UI falls back to initials. Name and kind have to be known for every Organization the caller's own
 * membership already vouches for, whichever one is active right now, or the switcher could not label its rows.
 */
public interface OrganizationCardLookSource {

    Map<String, CardLook> lookFor(Collection<String> organizationIds);

    /**
     * Name and kind of every Organization whose registry row exists, keyed by id, independent of {@link #lookFor}'s
     * ambient RLS scope. An id is absent only when the Organization does not exist here.
     */
    Map<String, RegisteredOrganization> registered(Collection<String> organizationIds);

    /**
     * {@code kind} is {@code dev.axonia.organization.api.OrganizationKind}'s raw enum name, carried as {@code String}
     * so that the identity module takes no compile-time dependency on the organization module.
     */
    record RegisteredOrganization(String name, String kind) {
    }

    /** A card's look; both parts nullable — consumers fall back to initials + derived hue. */
    record CardLook(String badgeUrl, String accentColor) {
    }
}
