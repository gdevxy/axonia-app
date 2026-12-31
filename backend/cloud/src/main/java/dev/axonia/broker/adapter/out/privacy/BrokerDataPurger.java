package dev.axonia.broker.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import lombok.RequiredArgsConstructor;

/**
 * Removes every identity broker row of one organization - hub tenant deletion's broker slice.
 * {@code sso_connection_domain} and {@code sso_connection_test_ticket} go with their connection by
 * {@code ON DELETE CASCADE}. None of these tables carries a foreign key to or from any identity table, so this purger
 * has no ordering dependency on {@code IdentityDataPurger}. {@code platform_account} is rooted at a person rather than
 * at an Organization, so a tenant's deletion leaves it to {@link BrokerPersonDataEraser}.
 */
@Component
@RequiredArgsConstructor
public class BrokerDataPurger implements OrganizationDataPurger {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public void purge(String organizationId) {

        var params = Map.of("org", organizationId);
        jdbc.update("DELETE FROM sso_email_domain_claim WHERE organization_id = :org", params);
        jdbc.update("DELETE FROM email_domain_settlement WHERE organization_id = :org", params);
        jdbc.update("DELETE FROM sso_succession_link WHERE organization_id = :org", params);
        jdbc.update("DELETE FROM sso_connection WHERE organization_id = :org", params);
    }
}
