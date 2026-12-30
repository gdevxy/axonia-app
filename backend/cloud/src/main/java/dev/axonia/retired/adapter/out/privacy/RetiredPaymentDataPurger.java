package dev.axonia.retired.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import lombok.RequiredArgsConstructor;

/**
 * Takes a closed company's plan, card and customer reference. Its usage, transactions and adjustments stay as the
 * record of what was earned; they name nobody. A person's own rows are theirs and not the company's, so none is touched
 * here.
 */
@Component
@RequiredArgsConstructor
public class RetiredPaymentDataPurger implements OrganizationDataPurger {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public void purge(String organizationId) {

        var params = Map.of("organization", organizationId);
        jdbc.update("DELETE FROM organization_plan WHERE organization_id = :organization", params);
        jdbc.update("DELETE FROM billing_payment_method WHERE organization_id = :organization", params);
        jdbc.update("DELETE FROM billing_customer WHERE organization_id = :organization", params);
    }
}
