package dev.axonia.support.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import lombok.RequiredArgsConstructor;

/** Removes every receipt of one organization, on tenant close. */
@Component
@RequiredArgsConstructor
public class SupportDataPurger implements OrganizationDataPurger {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public void purge(String organizationId) {

        jdbc.update("DELETE FROM support_report_receipt WHERE organization_id = :org", Map.of("org", organizationId));
    }
}
