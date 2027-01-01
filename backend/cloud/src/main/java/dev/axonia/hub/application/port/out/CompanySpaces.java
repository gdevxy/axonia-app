package dev.axonia.hub.application.port.out;

import dev.axonia.hub.domain.CompanySpace;

/** Asked and written under the RLS scope of the company. */
public interface CompanySpaces {

    void add(String organizationId, CompanySpace space);

    /** {@link CompanySpace#PROVISIONED} where nothing is stored. */
    CompanySpace of(String organizationId);

    void switchInviteLinks(String organizationId, boolean enabled);
}
