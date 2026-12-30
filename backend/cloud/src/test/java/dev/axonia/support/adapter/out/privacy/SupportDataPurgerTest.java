package dev.axonia.support.adapter.out.privacy;

import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudPurgerTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

class SupportDataPurgerTest extends CloudPurgerTestSupport {

    private static final String ORG = "default";
    private static final String MEMBER = "member-filing";
    private static final String NEIGHBOUR = "member-not-filing";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private SupportDataPurger purger;

    private void seedReceipt(String reference, String subject, String filedBy) {

        var params = new HashMap<String, Object>();
        params.put("ref", reference);
        params.put("subject", subject);
        params.put("org", ORG);
        params.put("filedBy", filedBy);
        jdbc.update("INSERT INTO support_report_receipt (reference, subject_id, organization_id, category, blocking, "
                + "delivery, filed_by_subject_id, created_at) VALUES (:ref, :subject, :org, 'INCIDENT', 'CRITICAL', "
                + "'ACCEPTED', :filedBy, now())", params);
    }

    @Test
    void purgeEmptiesTheOrganization() {

        seedReceipt("AX-FFFFFF", MEMBER, null);
        seedReceipt("AX-GGGGGG", NEIGHBOUR, null);

        purger.purge(ORG);

        assertThat(references()).isEmpty();
    }

    private List<String> references() {

        return jdbc.queryForList("SELECT reference FROM support_report_receipt ORDER BY reference", java.util.Map.of(),
                String.class);
    }
}
