package dev.axonia.broker.adapter.out.privacy;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.MemberErasure;

import static org.assertj.core.api.Assertions.assertThat;

class BrokerMemberDataEraserTest extends CloudFootprintTestSupport {

    private static final String ORG = "default";
    private static final String TARGET = "target-user";
    private static final String NEIGHBOUR = "neighbour-user";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private BrokerMemberDataEraser eraser;

    @Test
    void deletesTheTargetsSuccessionLinksAndSparesTheNeighbourAndTheConnection() {

        // given
        var connectionId = seedSsoConnection();
        seedSuccessionLink(connectionId, TARGET);
        seedSuccessionLink(connectionId, NEIGHBOUR);

        // when
        var counts = erase(TARGET);

        // then
        assertThat(counts.deleted()).isEqualTo(1);
        assertThat(counts.cleared()).isZero();
        assertThat(counts.anonymised()).isZero();
        assertThat(counts.mediaResidue()).isZero();
        assertThat(countLinksFor(TARGET)).isZero();
        assertThat(countLinksFor(NEIGHBOUR)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sso_connection WHERE id = :id", Map.of("id", connectionId),
                Long.class)).isEqualTo(1);
    }

    @Test
    void erasesAMemberWithNoSuccessionLinkWithoutFailing() {

        // when
        var counts = erase(TARGET);

        // then
        assertThat(counts.deleted()).isZero();
    }

    private ErasureCounts erase(String userId) {

        return eraser.erase(MemberErasure.builder().organizationId(ORG).userId(userId)
                .surrogateId("erased:test-surrogate").erasedAt(Instant.parse("2026-07-27T10:00:00Z")).build());
    }

    private Long seedSsoConnection() {

        return jdbc.queryForObject("INSERT INTO sso_connection (organization_id, protocol, display_name, status, "
                + "health, provider, keycloak_idp_alias, created_at, updated_at, version) VALUES (:org, 'OIDC', "
                + "'Eraser Test Connection', 'ACTIVE', 'UNKNOWN', 'GENERIC_OIDC', 'eraser-test-alias', now(), now(), 0) "
                + "RETURNING id", Map.of("org", ORG), Long.class);
    }

    private void seedSuccessionLink(Long connectionId, String userId) {

        jdbc.update(
                "INSERT INTO sso_succession_link (organization_id, sso_connection_id, user_id, matched_address, "
                        + "matched_by, linked_at, created_at, updated_at, version) VALUES (:org, :connection, :user, "
                        + ":address, 'EMAIL', now(), now(), now(), 0)",
                Map.of("org", ORG, "connection", connectionId, "user", userId, "address", userId + "@example.com"));
    }

    private long countLinksFor(String userId) {

        return jdbc.queryForObject(
                "SELECT count(*) FROM sso_succession_link WHERE organization_id = :org AND user_id = :user",
                Map.of("org", ORG, "user", userId), Long.class);
    }
}
