package dev.axonia.hub.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import lombok.RequiredArgsConstructor;

/** Nobody is told about a company that is gone. */
@Component
@RequiredArgsConstructor
public class CompanyNoticeDataPurger implements OrganizationDataPurger {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public void purge(String organizationId) {

        jdbc.update("DELETE FROM company_space_notice WHERE organization_id = :org", Map.of("org", organizationId));
    }
}
