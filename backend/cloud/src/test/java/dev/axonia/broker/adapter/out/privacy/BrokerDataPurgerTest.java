package dev.axonia.broker.adapter.out.privacy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudPurgerTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

class BrokerDataPurgerTest extends CloudPurgerTestSupport {

    private static final String ORG = "default";
    private static final String SURVIVING_ORG = "acme";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private BrokerDataPurger purger;

    @Test
    void purgeEmptiesEveryBrokerTableForTheOrganizationAndSparesAnother() {

        // given
        seedBrokerTables(ORG);
        seedBrokerTables(SURVIVING_ORG);

        // when
        purger.purge(ORG);

        // then
        for (var table : new String[]{"sso_connection", "sso_connection_domain", "sso_email_domain_claim",
                "email_domain_settlement", "sso_succession_link"}) {
            assertThat(count(table, ORG)).as(table).isZero();
            assertThat(count(table, SURVIVING_ORG)).as(table).isEqualTo(1);
        }
    }

    private void seedBrokerTables(String org) {

        var connectionId = jdbc.queryForObject("INSERT INTO sso_connection (organization_id, protocol, display_name, "
                + "status, health, provider, keycloak_idp_alias, created_at, updated_at, version) VALUES (:org, "
                + "'SAML', 'Purger Test Connection', 'ACTIVE', 'UNKNOWN', 'GENERIC_OIDC', :alias, now(), now(), 0) "
                + "RETURNING id", Map.of("org", org, "alias", "purger-test-" + org), Long.class);
        jdbc.update(
                "INSERT INTO sso_connection_domain (sso_connection_id, organization_id, domain, keycloak_idp_alias, "
                        + "created_at, updated_at, version) VALUES (:connection, :org, :domain, :alias, now(), now(), 0)",
                Map.of("connection", connectionId, "org", org, "domain", "purger-test-" + org + ".example", "alias",
                        "purger-test-" + org));
        jdbc.update(
                "INSERT INTO sso_email_domain_claim (organization_id, domain, token, verified_at, created_at, "
                        + "updated_at, version) VALUES (:org, :domain, 'purger-test-token', now(), now(), now(), 0)",
                Map.of("org", org, "domain", "purger-test-" + org + ".example"));
        jdbc.update("INSERT INTO email_domain_settlement (organization_id, domain, due_at) "
                + "VALUES (:org, 'purged.example', now())", Map.of("org", org));
        jdbc.update(
                "INSERT INTO sso_succession_link (organization_id, sso_connection_id, user_id, matched_address, "
                        + "matched_by, linked_at, created_at, updated_at, version) VALUES (:org, :connection, "
                        + "'purger-test-user', 'purger-test@example.com', 'EMAIL', now(), now(), now(), 0)",
                Map.of("org", org, "connection", connectionId));
    }

    private long count(String table, String org) {

        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE organization_id = :org",
                Map.of("org", org), Long.class);
    }
}
