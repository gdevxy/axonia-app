package dev.axonia.hub.adapter.out.privacy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudPurgerTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

class CompanyNoticeDataPurgerTest extends CloudPurgerTestSupport {

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private CompanyNoticeDataPurger sut;

    @Test
    void theNoticesOfOneOrganizationGo() {

        // given
        List.of("northwind", "southwind").forEach(this::seedNotice);

        // when
        sut.purge("northwind");

        // then
        assertThat(jdbc.queryForList("SELECT organization_id FROM company_space_notice", Map.of(), String.class))
                .containsExactly("southwind");
    }

    private void seedNotice(String organizationId) {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES (:org, 'Company', "
                + "'ENTERPRISE', now(), now())", Map.of("org", organizationId));
        jdbc.update("INSERT INTO company_space_notice (organization_id, subject, community_name, created_at) "
                + "VALUES (:org, 'alice', 'Platform Guild', now())", Map.of("org", organizationId));
    }
}
