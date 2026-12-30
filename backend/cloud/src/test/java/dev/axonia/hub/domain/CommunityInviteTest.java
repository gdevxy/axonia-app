package dev.axonia.hub.domain;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CommunityInviteTest {

    private static final Instant NOW = Instant.parse("2026-07-08T12:00:00Z");

    private static CommunityInvite.CommunityInviteBuilder usable() {
        return CommunityInvite.builder().organizationId("hub-a").code("c").createdBy("sub-1").useCount(0);
    }

    @Test
    void isUsable_whenNoLimitsSet() {
        assertThat(usable().build().isUsable(NOW)).isTrue();
    }

    @Test
    void isUsable_untilExpiry() {
        assertThat(usable().expiresAt(NOW.plusSeconds(1)).build().isUsable(NOW)).isTrue();
        assertThat(usable().expiresAt(NOW).build().isUsable(NOW)).isFalse();
        assertThat(usable().expiresAt(NOW.minusSeconds(1)).build().isUsable(NOW)).isFalse();
    }

    @Test
    void isUsable_untilUsesExhausted() {
        assertThat(usable().maxUses(2).useCount(1).build().isUsable(NOW)).isTrue();
        assertThat(usable().maxUses(2).useCount(2).build().isUsable(NOW)).isFalse();
    }

    @Test
    void isUsable_neverWhenRevoked() {
        assertThat(usable().revokedAt(NOW).build().isUsable(NOW)).isFalse();
    }
}
