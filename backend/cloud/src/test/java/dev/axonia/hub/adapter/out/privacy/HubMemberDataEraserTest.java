package dev.axonia.hub.adapter.out.privacy;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.shared.api.personaldata.MemberErasure;

import static org.assertj.core.api.Assertions.assertThat;

class HubMemberDataEraserTest extends CloudFootprintTestSupport {

    private static final String ORG = "default";
    private static final String OTHER_ORG = "other-org";
    private static final String TARGET = "target-user";
    private static final String NEIGHBOUR = "neighbour-user";
    private static final String SURROGATE = "erased:test-surrogate";
    private static final Instant ERASED_AT = Instant.parse("2026-07-27T10:00:00Z");

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private HubMemberDataEraser eraser;

    @Test
    void anonymisesInviteAuthorshipWithoutChangingTheCountOrRevokingTheInvite() {

        seedInvite(ORG, TARGET, "target-code");
        seedInvite(ORG, NEIGHBOUR, "neighbour-code");
        // same user id, but a different organization - erasing the target in ORG must not touch it
        seedInvite(OTHER_ORG, TARGET, "other-org-code");

        var before = jdbc.queryForObject("SELECT count(*) FROM community_invite WHERE organization_id = :org",
                Map.of("org", ORG), Long.class);

        var counts = eraser.erase(MemberErasure.builder().organizationId(ORG).userId(TARGET).surrogateId(SURROGATE)
                .erasedAt(ERASED_AT).build());

        assertThat(counts.anonymised()).isEqualTo(1);
        // the invite count is the point: a row that vanishes is a number that silently changes for everyone else
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_invite WHERE organization_id = :org",
                Map.of("org", ORG), Long.class)).isEqualTo(before);
        assertThat(createdBy("target-code")).isEqualTo(SURROGATE);
        assertThat(createdBy("neighbour-code")).isEqualTo(NEIGHBOUR);
        // the other-organization invite is untouched: same user id, wrong tenant
        assertThat(createdBy("other-org-code")).isEqualTo(TARGET);
        // the invite stays live and usable - only its author becomes nobody
        assertThat(isRevoked("target-code")).isFalse();
    }

    /**
     * An anonymised row must also come out of the erasure with a fresh {@code version} and an {@code updated_at} taken
     * from the erasure's own instant. Leaving the version alone lets a request that loaded the row first still satisfy
     * its own optimistic-lock predicate and write the pre-erasure subject straight back.
     */
    @Test
    void anAnonymisedInviteIsVersionBumpedAndStampedWithTheErasuresOwnInstant() {

        seedInvite(ORG, TARGET, "target-code");

        eraser.erase(MemberErasure.builder().organizationId(ORG).userId(TARGET).surrogateId(SURROGATE)
                .erasedAt(ERASED_AT).build());

        var row = jdbc.queryForMap("SELECT version, updated_at FROM community_invite WHERE code = 'target-code'",
                Map.of());
        assertThat(row).containsEntry("version", 1L).containsEntry("updated_at", Timestamp.from(ERASED_AT));
    }

    private void seedInvite(String org, String createdBy, String code) {

        jdbc.update(
                "INSERT INTO community_invite (organization_id, code, created_by, use_count, created_at, "
                        + "updated_at, version) VALUES (:org, :code, :createdBy, 0, now(), now(), 0)",
                Map.of("org", org, "code", code, "createdBy", createdBy));
    }

    private String createdBy(String code) {

        return jdbc.queryForObject("SELECT created_by FROM community_invite WHERE code = :code", Map.of("code", code),
                String.class);
    }

    private boolean isRevoked(String code) {

        return jdbc.queryForObject("SELECT revoked_at IS NOT NULL FROM community_invite WHERE code = :code",
                Map.of("code", code), Boolean.class);
    }

    @Test
    void aNoticeGoesWithThePersonItIsMeantForAndInThisOrganizationAlone() {

        // given
        seedNotice(ORG, TARGET);
        seedNotice(ORG, NEIGHBOUR);
        seedNotice(OTHER_ORG, TARGET);

        // when
        var counts = eraser.erase(MemberErasure.builder().organizationId(ORG).userId(TARGET).surrogateId(SURROGATE)
                .erasedAt(ERASED_AT).build());

        // then
        assertThat(counts.deleted()).isOne();
        assertThat(jdbc.queryForList("SELECT organization_id || '/' || subject FROM company_space_notice", Map.of(),
                String.class)).containsExactlyInAnyOrder(ORG + "/" + NEIGHBOUR, OTHER_ORG + "/" + TARGET);
    }

    private void seedNotice(String org, String subject) {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES (:org, 'Northwind', "
                + "'ENTERPRISE', now(), now()) ON CONFLICT (id) DO NOTHING", Map.of("org", org));
        jdbc.update("INSERT INTO company_space_notice (organization_id, subject, community_name, created_at) "
                + "VALUES (:org, :subject, 'Platform Guild', now())", Map.of("org", org, "subject", subject));
    }
}
