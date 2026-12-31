package dev.axonia.departure.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class DepartureDataPurger implements OrganizationDataPurger {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public void purge(String organizationId) {

        jdbc.update("DELETE FROM organization_departure WHERE organization_id = :org", Map.of("org", organizationId));
        jdbc.update("DELETE FROM organization_return WHERE organization_id = :org", Map.of("org", organizationId));
    }
}
