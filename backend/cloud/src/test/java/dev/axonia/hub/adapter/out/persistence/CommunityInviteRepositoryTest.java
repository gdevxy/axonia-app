package dev.axonia.hub.adapter.out.persistence;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import dev.axonia.JdbcTestSupport;
import dev.axonia.hub.domain.InviteCodes;

import static org.assertj.core.api.Assertions.assertThat;

class CommunityInviteRepositoryTest extends JdbcTestSupport {

    @Autowired
    private CommunityInviteRepository sut;

    private CommunityInviteEntity saved(Integer maxUses, Instant expiresAt) {
        return sut.save(CommunityInviteEntity.builder().organizationId("hub-a").code(InviteCodes.next())
                .createdBy("sub-1").maxUses(maxUses).expiresAt(expiresAt).useCount(0).build());
    }

    @Test
    void consumeUse_incrementsWhileValid() {
        // given
        var invite = saved(2, null);

        // when / then — two uses succeed, the third finds the invite dead
        assertThat(sut.consumeUse(invite.getId())).isEqualTo(1);
        assertThat(sut.consumeUse(invite.getId())).isEqualTo(1);
        assertThat(sut.consumeUse(invite.getId())).isZero();
    }

    @Test
    void consumeUse_refusesExpired() {
        // given
        var invite = saved(null, Instant.now().minusSeconds(60));

        // when / then
        assertThat(sut.consumeUse(invite.getId())).isZero();
    }

    @Test
    void consumeUse_refusesRevoked() {
        // given
        var invite = saved(null, null);
        sut.save(invite.toBuilder().revokedAt(Instant.now()).build());

        // when / then
        assertThat(sut.consumeUse(invite.getId())).isZero();
    }

    @Test
    void findByCode_roundTrips() {
        // given
        var invite = saved(null, null);

        // when / then
        assertThat(sut.findByCode(invite.getCode()))
                .hasValueSatisfying(found -> assertThat(found.getCreatedBy()).isEqualTo("sub-1"));
    }

    @Test
    void deleteByOrganizationId_purgesOnlyThatOrg() {
        // given
        saved(null, null);
        sut.save(CommunityInviteEntity.builder().organizationId("hub-b").code(InviteCodes.next()).createdBy("sub-2")
                .useCount(0).build());

        // when
        sut.deleteByOrganizationId("hub-a");

        // then
        assertThat(sut.findByOrganizationIdOrderByCreatedAtDesc("hub-a")).isEmpty();
        assertThat(sut.findByOrganizationIdOrderByCreatedAtDesc("hub-b")).hasSize(1);
    }

    @Test
    void revokeAll_revokesWhatStillWorksInThatHubAlone() {

        // given
        var live = saved(null, null);
        var earlier = Instant.parse("2026-07-01T00:00:00Z");
        var revoked = sut.save(saved(null, null).toBuilder().revokedAt(earlier).build());
        var elsewhere = sut.save(CommunityInviteEntity.builder().organizationId("hub-b").code(InviteCodes.next())
                .createdBy("sub-2").useCount(0).build());
        var at = Instant.parse("2026-08-01T00:00:00Z");

        // when
        sut.revokeAll("hub-a", at);

        // then
        var actual = sut.findById(live.getId()).orElseThrow();
        assertThat(actual.getRevokedAt()).isEqualTo(at);
        assertThat(actual.getUpdatedAt()).isEqualTo(at);
        assertThat(actual.getVersion()).isEqualTo(live.getVersion() + 1);
        assertThat(sut.findById(revoked.getId()).orElseThrow().getRevokedAt()).isEqualTo(earlier);
        assertThat(sut.findById(elsewhere.getId()).orElseThrow().getRevokedAt()).isNull();
    }
}
