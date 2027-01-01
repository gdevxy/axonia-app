package dev.axonia.hub.application.port.out;

import java.util.Collection;
import java.util.Optional;

/** Who still has to be told that their community belongs to a company now. Used under the RLS scope of the company. */
public interface CompanyNoticeStore {

    void add(String organizationId, Collection<String> subjects, String communityName);

    /** The name of the community this person is to be told about, empty when there is nothing to tell. */
    Optional<String> communityNameFor(String organizationId, String subject);

    void remove(String organizationId, String subject);
}
