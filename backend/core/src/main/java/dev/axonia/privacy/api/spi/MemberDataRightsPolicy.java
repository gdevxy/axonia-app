package dev.axonia.privacy.api.spi;

import java.util.Optional;

/**
 * Who exercises the data rights over what an Organization holds about its members: each member for themselves, by
 * exporting their own data and erasing their own account, or the Organization for all of them, whose administrator then
 * exports the whole Organization.
 *
 * <p>
 * With no contributor every right is the Organization's. A contributor returns empty where it has no opinion; at most
 * one may answer each question.
 */
public interface MemberDataRightsPolicy {

    /** Reads nothing yet: see {@link PersonRights}. */
    Optional<PersonRights> rightsOf(String subject);

    /** Whether the Organization exports everything it holds about its members at once. */
    Optional<Boolean> exportedByTheOrganization(String organizationId);
}
