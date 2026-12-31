package dev.axonia.identity.api;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ForbiddenException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

@MockitoSettings
class MembershipGateTest {

    @Mock
    private OrganizationRegistry organizations;

    private final Set<String> ended = new HashSet<>();

    /** The membership ends while this caller waits for the lock, which only a read after it can see. */
    @Test
    void aMembershipThatEndsWhileWaitingForTheLockIsSeen() {

        // given
        doAnswer(invocation -> {
            ended.add("alice");
            return null;
        }).when(organizations).lockMembership("acme");
        var sut = new MembershipGate(organizations, FixedMemberPresence.outside(ended));

        // when / then
        assertThatThrownBy(() -> sut.requireNotEnded("acme", "alice")).isInstanceOf(ForbiddenException.class)
                .extracting("code").isEqualTo("membership_ended");
    }

    @Test
    void anybodyElsePasses() {

        // given
        var sut = new MembershipGate(organizations, FixedMemberPresence.everybodyIn());

        // when / then
        assertThatCode(() -> sut.requireNotEnded("acme", "alice")).doesNotThrowAnyException();
        verify(organizations).lockMembership("acme");
    }
}
