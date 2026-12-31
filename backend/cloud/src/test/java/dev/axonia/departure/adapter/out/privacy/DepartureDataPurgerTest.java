package dev.axonia.departure.adapter.out.privacy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudPurgerTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

class DepartureDataPurgerTest extends CloudPurgerTestSupport {

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private DepartureDataPurger purger;

    @Test
    void purgingAnOrganizationTakesItsDeparturesAndNoOthers() {

        // given
        List.of("purged-org", "kept-org").forEach(organizationId -> {
            jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES (:org, 'Org', "
                    + "'ENTERPRISE', now(), now())", Map.of("org", organizationId));
            jdbc.update("INSERT INTO organization_departure (organization_id, subject, reason, departed_at) "
                    + "VALUES (:org, 'alice', 'LEFT', now())", Map.of("org", organizationId));
            jdbc.update("INSERT INTO organization_return (organization_id, subject, returned_at) "
                    + "VALUES (:org, 'bob', now())", Map.of("org", organizationId));
        });

        // when
        purger.purge("purged-org");

        // then
        assertThat(jdbc.queryForList("SELECT organization_id FROM organization_departure", Map.of(), String.class))
                .containsExactly("kept-org");
        assertThat(jdbc.queryForList("SELECT organization_id FROM organization_return", Map.of(), String.class))
                .containsExactly("kept-org");
    }
}
