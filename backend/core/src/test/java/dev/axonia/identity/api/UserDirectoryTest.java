package dev.axonia.identity.api;

import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.axonia.identity.api.UserDirectory.MemberStatus;

import static org.assertj.core.api.Assertions.assertThat;

class UserDirectoryTest {

    /** An immutable set refuses a null question, and somebody who has not signed in yet has no subject to ask about. */
    @Test
    void somebodyWithoutASubjectIsJudgedByTheirProfileAlone() {

        assertThat(UserDirectory.statusOf(null, true, Set.of("bob"))).isEqualTo(MemberStatus.PRESENT);
        assertThat(UserDirectory.statusOf(null, false, Set.of("bob"))).isEqualTo(MemberStatus.DEACTIVATED);
    }

    @Test
    void anEndedMembershipOutweighsAnActiveProfile() {

        assertThat(UserDirectory.statusOf("bob", true, Set.of("bob"))).isEqualTo(MemberStatus.DEACTIVATED);
        assertThat(UserDirectory.statusOf("alice", true, Set.of("bob"))).isEqualTo(MemberStatus.PRESENT);
    }
}
